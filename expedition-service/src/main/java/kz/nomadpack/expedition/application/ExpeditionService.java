package kz.nomadpack.expedition.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.common.security.Ownership;
import kz.nomadpack.expedition.client.CatalogClient;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.domain.LoadoutItem;
import kz.nomadpack.expedition.mapper.ExpeditionMapper;
import kz.nomadpack.expedition.persistence.ExpeditionRepository;
import kz.nomadpack.expedition.web.ExpeditionDtos.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExpeditionService {
    private final ExpeditionRepository repo;
    private final CatalogClient catalog;
    private final TransactionTemplate tx;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper objectMapper;

    public ExpeditionService(ExpeditionRepository repo, CatalogClient catalog, PlatformTransactionManager txManager,
                             KafkaTemplate<String, String> kafka, ObjectMapper objectMapper) {
        this.repo = repo;
        this.catalog = catalog;
        this.tx = new TransactionTemplate(txManager);
        this.kafka = kafka;
        this.objectMapper = objectMapper;
    }

    // ---------- чтение ----------

    public Page<TripSummary> list(Authentication auth, ExpeditionTrip.Status status, ExpeditionTrip.Season season,
                                  Integer minTemp, Boolean favorite, int page, int size) {
        // Админ и гид видят все походы, турист только свои
        UUID owner = (Ownership.isAdmin(auth) || isGuide(auth)) ? null : Ownership.userId(auth);
        Specification<ExpeditionTrip> spec = (root, query, cb) -> {
            var p = new ArrayList<Predicate>();
            if (owner != null) p.add(cb.equal(root.get("ownerId"), owner));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (season != null) p.add(cb.equal(root.get("season"), season));
            if (minTemp != null) p.add(cb.greaterThanOrEqualTo(root.<Integer>get("minTemperatureC"), minTemp));
            if (favorite != null) p.add(cb.equal(root.get("favorite"), favorite));
            return cb.and(p.toArray(Predicate[]::new));
        };
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repo.findAll(spec, pageable).map(ExpeditionMapper::toSummary);
    }

    public TripView get(Authentication auth, UUID id) {
        var trip = repo.findWithLoadout(id).orElseThrow(() -> notFound(id));
        if (!isGuide(auth)) Ownership.requireOwnerOrAdmin(auth, trip.getOwnerId());
        return ExpeditionMapper.toView(trip);
    }

    // ---------- поход ----------

    public TripView create(Authentication auth, TripRequest request) {
        var trip = new ExpeditionTrip(Ownership.userId(auth), request);
        return inTx(() -> ExpeditionMapper.toView(repo.save(trip)));
    }

    public TripView update(Authentication auth, UUID id, TripRequest request) {
        return inTx(() -> {
            var trip = loadOwned(auth, id);
            requireEditable(trip);
            if (trip.totalWeightGrams() > request.maxWeightGrams()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "New weight limit is below the current backpack weight (" + trip.totalWeightGrams() + " g)");
            }
            trip.update(request);
            return ExpeditionMapper.toView(trip);
        });
    }

    public void delete(Authentication auth, UUID id) {
        inTx(() -> {
            var trip = loadOwned(auth, id);
            if (!trip.deletable()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Expedition in status " + trip.getStatus() + " cannot be deleted");
            }
            repo.delete(trip);
            return null;
        });
    }

    public TripView toggleFavorite(Authentication auth, UUID id) {
        return inTx(() -> {
            var trip = loadOwned(auth, id);
            trip.toggleFavorite();
            return ExpeditionMapper.toView(trip);
        });
    }

    // ---------- рюкзак ----------

    public TripView addItem(Authentication auth, String bearerToken, UUID id, LoadoutRequest request) {
        // Быстрые проверки до похода в каталог, чтобы не дёргать его зря
        var head = repo.findById(id).orElseThrow(() -> notFound(id));
        Ownership.requireOwnerOrAdmin(auth, head.getOwnerId());
        requireEditable(head);

        // Вызов в каталог (REST + Circuit Breaker) делаем вне транзакции БД
        var gear = catalog.fetch(request.gearItemId(), bearerToken);

        return inTx(() -> {
            var trip = loadOwned(auth, id);
            requireEditable(trip);
            if (trip.hasGear(gear.id())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Gear item " + gear.id() + " is already in the backpack");
            }
            int quantity = request.quantityOrOne();
            long newTotal = (long) trip.totalWeightGrams() + (long) gear.weightGrams() * quantity;
            if (newTotal > trip.getMaxWeightGrams()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Weight limit exceeded: " + newTotal + " g of " + trip.getMaxWeightGrams() + " g");
            }
            trip.addItem(new LoadoutItem(trip, gear, quantity, request.source()));
            return ExpeditionMapper.toView(trip);
        });
    }

    public void removeItem(Authentication auth, UUID id, UUID itemId) {
        inTx(() -> {
            var trip = loadOwned(auth, id);
            requireEditable(trip);
            if (!trip.removeItem(itemId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Loadout item " + itemId + " not found");
            }
            return null;
        });
    }

    // ---------- Survival Check и подтверждение ----------

    public SurvivalCheck checkSurvival(Authentication auth, UUID id) {
        var trip = repo.findWithLoadout(id).orElseThrow(() -> notFound(id));
        Ownership.requireOwnerOrAdmin(auth, trip.getOwnerId());
        var issues = new ArrayList<String>();
        if (trip.totalWeight().exceeds(trip.weightLimit())) {
            issues.add("Превышен лимит веса рюкзака");
        }
        if (!trip.survivalReady()) {
            issues.add("Для заданной температуры нужны подходящие спальник и палатка");
        }
        return new SurvivalCheck(issues.isEmpty(), trip.totalWeightGrams(),
                trip.getMaxWeightGrams(), List.copyOf(issues));
    }

    public SurvivalCheck confirm(Authentication auth, UUID id, String correlationId, String paymentToken) {
        return inTx(() -> {
            var trip = loadOwned(auth, id);
            requireEditable(trip);

            var check = checkSurvival(auth, id);
            if (!check.passed()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        String.join("; ", check.issues()));
            }

            var rentalItems = trip.getLoadout().stream()
                    .filter(i -> i.getSource() == LoadoutItem.Source.RENTAL)
                    .map(i -> new RentalItemRequest(i.getGearItemId(), i.getName(), i.getQuantity(),
                            i.getRentalPrice()))
                    .toList();

            // Всё своё, арендовать нечего: сразу готов, в Kafka не пишем
            if (rentalItems.isEmpty()) {
                trip.markReady();
                return check;
            }

            trip.confirmPending();
            // Lock the updated row before Kafka can deliver a rental result.
            repo.flush();

            var event = new ExpeditionConfirmRequestedEvent(
                    UUID.randomUUID(),
                    Instant.now(),
                    correlationId,
                    trip.getId(),
                    trip.getOwnerId(),
                    trip.getBudget(),
                    paymentToken,
                    rentalItems
            );

            try {
                kafka.send(
                        ExpeditionConfirmRequestedEvent.TOPIC,
                        trip.getId().toString(),
                        objectMapper.writeValueAsString(event)
                ).get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Не удалось отправить запрос аренды",
                        e
                );
            }

            return check;
        });
    }

    // ---------- внутреннее ----------

    private ExpeditionTrip loadOwned(Authentication auth, UUID id) {
        var trip = repo.findForUpdate(id).orElseThrow(() -> notFound(id));
        Ownership.requireOwnerOrAdmin(auth, trip.getOwnerId());
        return trip;
    }

    private static void requireEditable(ExpeditionTrip trip) {
        if (!trip.editable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Expedition in status " + trip.getStatus() + " cannot be changed");
        }
    }

    private static ResponseStatusException notFound(UUID id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Expedition " + id + " not found");
    }

    private static boolean isGuide(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_GUIDE".equals(a.getAuthority()));
    }

    private <T> T inTx(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }
}