package kz.nomadpack.expedition.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import kz.nomadpack.common.events.RentalRejectedEvent;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.persistence.ExpeditionRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class RentalResultListener {
    private final ExpeditionRepository repo;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private static final String CANCELLED_BY_OWNER = "CANCELLED_BY_OWNER";

    RentalResultListener(
            ExpeditionRepository repo,
            PlatformTransactionManager txManager,
            ObjectMapper json
    ) {
        this.repo = repo;
        this.tx = new TransactionTemplate(txManager);
        this.json = json;
    }

    @KafkaListener(topics = RentalConfirmedEvent.TOPIC, groupId = "expedition-service")
    public void onResult(String payload) throws Exception {
        var node = json.readTree(payload);
        String eventType = node.path("eventType").asText();
        UUID expeditionId = UUID.fromString(node.path("expeditionId").asText());

        if (RentalConfirmedEvent.EVENT_TYPE.equals(eventType)) {
            json.treeToValue(node, RentalConfirmedEvent.class);
            apply(expeditionId, eventType, null);
        } else if (RentalRejectedEvent.EVENT_TYPE.equals(eventType)) {
            var rejected = json.treeToValue(node, RentalRejectedEvent.class);
            apply(expeditionId, eventType, rejected.reason());
        } else {
            throw new IllegalArgumentException("Unknown rental result eventType: " + eventType);
        }
    }

    private void apply(UUID expeditionId, String eventType, String reason) {
        tx.executeWithoutResult(status ->
                repo.lockForRentalResult(expeditionId).ifPresent(trip -> {
                    var current = trip.getStatus();
                    if (RentalConfirmedEvent.EVENT_TYPE.equals(eventType)) {
                        if (current == ExpeditionTrip.Status.PENDING_PROVISIONING) trip.markReady();
                    } else if (CANCELLED_BY_OWNER.equals(reason)) {
                        // отмена подтверждённой аренды: поход больше не готов
                        if (current == ExpeditionTrip.Status.PENDING_PROVISIONING
                                || current == ExpeditionTrip.Status.READY_FOR_EXPEDITION) trip.markCancelled();
                    } else if (current == ExpeditionTrip.Status.PENDING_PROVISIONING) {
                        trip.markPackingFailed();   // отказ оплаты или бюджета: компенсация
                    }
                })
        );
    }
    }
