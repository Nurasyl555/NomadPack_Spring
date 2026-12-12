package kz.nomadpack.rental.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.logging.CorrelationIdFilter;
import kz.nomadpack.common.security.Ownership;
import kz.nomadpack.rental.domain.Money;
import kz.nomadpack.rental.domain.RentalNotFoundException;
import kz.nomadpack.rental.domain.RentalOrder;
import kz.nomadpack.rental.domain.RentalOrderLine;
import kz.nomadpack.rental.domain.RentalStatus;
import kz.nomadpack.rental.mapper.RentalMapper;
import kz.nomadpack.rental.persistence.RentalOrderEntity;
import kz.nomadpack.rental.persistence.RentalOrderRepository;
import kz.nomadpack.rental.web.CreateRentalOrderRequest;
import kz.nomadpack.rental.web.RentalOrderResponse;
import kz.nomadpack.rental.web.RentalOrderSummaryResponse;
import kz.nomadpack.rental.web.RentalSearchFilter;
import kz.nomadpack.rental.web.RentalStatsResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {

    private static final Logger log = LoggerFactory.getLogger(RentalService.class);

    private final RentalOrderRepository repository;
    private final RentalMapper mapper;
    private final PaymentGateway paymentGateway;
    private final RentalEventPublisher publisher;
    private final RentalMetrics metrics;
    private final Clock clock;

    public RentalService(
            RentalOrderRepository repository,
            RentalMapper mapper,
            PaymentGateway paymentGateway,
            RentalEventPublisher publisher,
            RentalMetrics metrics) {
        this.repository = repository;
        this.mapper = mapper;
        this.paymentGateway = paymentGateway;
        this.publisher = publisher;
        this.metrics = metrics;
        this.clock = Clock.systemUTC();
    }

    @Transactional(readOnly = true)
    public PagedModel<RentalOrderSummaryResponse> list(Authentication auth, RentalSearchFilter filter) {
        UUID scopedOwner = isGuideOrAdmin(auth) ? null : Ownership.userId(auth);
        int page = filter.page() == null ? 0 : filter.page();
        int size = filter.size() == null ? 20 : filter.size();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = repository.findAll(filter.toSpecification(scopedOwner), pageable)
                .map(mapper::toSummary);
        return new PagedModel<>(result);
    }

    @Transactional(readOnly = true)
    public RentalOrderResponse getById(Authentication auth, UUID id) {
        var entity = repository.findWithLinesById(id)
                .orElseThrow(() -> new RentalNotFoundException("Rental order not found: " + id));
        Ownership.requireOwnerOrAdmin(auth, entity.getOwnerId());
        return mapper.toResponse(entity);
    }

    @Transactional(readOnly = true)
    public RentalOrderResponse getByExpeditionId(Authentication auth, UUID expeditionId) {
        var entity = repository.findWithLinesByExpeditionId(expeditionId)
                .orElseThrow(() -> new RentalNotFoundException("Rental order not found for expedition: " + expeditionId));
        Ownership.requireOwnerOrAdmin(auth, entity.getOwnerId());
        return mapper.toResponse(entity);
    }

    @Transactional
    public RentalOrderResponse createOrder(Authentication auth, CreateRentalOrderRequest request) {
        UUID ownerId = Ownership.userId(auth);
        var lines = mapper.fromRequestLines(request.items());
        String correlationId = currentCorrelationId();
        var saved = provisionInternal(
                request.expeditionId(),
                ownerId,
                Money.of(request.budgetLimit()),
                request.paymentToken(),
                lines,
                correlationId
        );
        return mapper.toResponse(saved);
    }

    @Transactional
    public RentalOrderResponse processExpeditionConfirm(ExpeditionConfirmRequestedEvent event) {
        var lines = mapper.fromEventLines(event.rentalItems());
        String correlationId = (event.correlationId() == null || event.correlationId().isBlank())
                ? currentCorrelationId()
                : event.correlationId();
        var saved = provisionInternal(
                event.expeditionId(),
                event.userId(),
                Money.of(event.tripBudget()),
                event.paymentToken(),
                lines,
                correlationId
        );
        return mapper.toResponse(saved);
    }

    @Transactional
    public RentalOrderResponse cancel(Authentication auth, UUID id) {
        var entity = repository.findWithLinesById(id)
                .orElseThrow(() -> new RentalNotFoundException("Rental order not found: " + id));
        Ownership.requireOwnerOrAdmin(auth, entity.getOwnerId());

        var domainOrder = mapper.toDomain(entity);
        Instant now = clock.instant();
        domainOrder.cancel(now);

        entity.applyStateChange(domainOrder.getStatus(), domainOrder.getRejectionReason(), now);
        var saved = repository.save(entity);
        metrics.recordCancelled();
        publisher.publishRejected(saved.getExpeditionId(), saved.getRejectionReason(), currentCorrelationId());
        log.info("Cancelled rentalOrderId={} for expeditionId={}", saved.getId(), saved.getExpeditionId());
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(UUID id) {
        var entity = repository.findById(id)
                .orElseThrow(() -> new RentalNotFoundException("Rental order not found: " + id));
        repository.delete(entity);
    }

    @Transactional(readOnly = true)
    public RentalStatsResponse stats() {
        var proj = repository.fetchStats();
        return new RentalStatsResponse(
                proj.getTotalOrders(),
                proj.getConfirmedOrders(),
                proj.getRejectedOrders(),
                proj.getCancelledOrders(),
                proj.getTotalConfirmedRevenue() == null ? BigDecimal.ZERO : proj.getTotalConfirmedRevenue()
        );
    }

    private RentalOrderEntity provisionInternal(
            UUID expeditionId,
            UUID ownerId,
            Money budgetLimit,
            String paymentToken,
            List<RentalOrderLine> lines,
            String correlationId) {
        var existing = repository.findWithLinesByExpeditionId(expeditionId);
        if (existing.isPresent()) {
            var previous = existing.get();
            if (!previous.getOwnerId().equals(ownerId)) {
                throw new AccessDeniedException("Rental order for expedition belongs to another user");
            }
            if (previous.getStatus() != RentalStatus.REJECTED) {
                log.info("Idempotent hit: rental order already exists for expeditionId={}", expeditionId);
                return previous;
            }
            // Заказ был отклонён, турист поправил поход и подтвердил снова: считаем заново.
            // Иначе в Kafka ничего не уйдёт и поход навсегда останется в PENDING_PROVISIONING.
            log.info("Retry after rejection: re-evaluating expeditionId={}", expeditionId);
            repository.delete(previous);
            repository.flush();   // expedition_id уникален: старая строка должна уйти до вставки новой
        }

        Instant now = clock.instant();
        Money total = RentalOrder.calculateTotal(lines);
        RentalOrder domainOrder;

        if (total.exceeds(budgetLimit)) {
            domainOrder = RentalOrder.createRejected(
                    expeditionId, ownerId, budgetLimit, paymentToken, "INSUFFICIENT_BUDGET", lines, now);
        } else {
            var payment = paymentGateway.authorize(expeditionId, total, paymentToken);
            if (payment.approved()) {
                domainOrder = RentalOrder.createConfirmed(
                        expeditionId, ownerId, budgetLimit, paymentToken, payment.reference(), lines, now);
            } else {
                domainOrder = RentalOrder.createRejected(
                        expeditionId, ownerId, budgetLimit, paymentToken, payment.declineReason(), lines, now);
            }
        }

        var saved = repository.save(mapper.toEntity(domainOrder));
        if (saved.getStatus() == RentalStatus.CONFIRMED) {
            metrics.recordConfirmed(saved.getTotalAmount());
            publisher.publishConfirmed(saved, correlationId);
        } else {
            metrics.recordRejected(saved.getRejectionReason());
            publisher.publishRejected(saved.getExpeditionId(), saved.getRejectionReason(), correlationId);
        }
        return saved;
    }

    private static boolean isGuideOrAdmin(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_GUIDE".equals(a.getAuthority()));
    }

    private static String currentCorrelationId() {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        return (id == null || id.isBlank()) ? UUID.randomUUID().toString() : id;
    }
}
