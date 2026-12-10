package kz.nomadpack.expedition;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import kz.nomadpack.common.events.RentalRejectedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class RentalResultListener {
    private final ExpeditionRepository repo;
    private final TransactionTemplate tx;
    private final ObjectMapper json;

    RentalResultListener(
            ExpeditionRepository repo,
            PlatformTransactionManager txManager,
            ObjectMapper json
    ) {
        this.repo = repo;
        this.tx = new TransactionTemplate(txManager);
        this.json = json;
    }

    @KafkaListener(
            topics = RentalConfirmedEvent.TOPIC,
            groupId = "expedition-service"
    )
    public void onResult(String payload) throws Exception {
        var node = json.readTree(payload);
        String eventType = node.path("eventType").asText();
        UUID expeditionId = UUID.fromString(node.path("expeditionId").asText());

        if (RentalConfirmedEvent.EVENT_TYPE.equals(eventType)) {
            json.treeToValue(node, RentalConfirmedEvent.class);
            updateStatus(expeditionId, true);
        } else if (RentalRejectedEvent.EVENT_TYPE.equals(eventType)) {
            json.treeToValue(node, RentalRejectedEvent.class);
            updateStatus(expeditionId, false);
        } else {
            throw new IllegalArgumentException(
                    "Unknown rental result eventType: " + eventType
            );
        }
    }

    private void updateStatus(UUID expeditionId, boolean confirmed) {
        tx.executeWithoutResult(status ->
                repo.lockForRentalResult(expeditionId).ifPresent(trip -> {
                    if (trip.getStatus()
                            != ExpeditionTrip.Status.PENDING_PROVISIONING) {
                        return;
                    }

                    if (confirmed) {
                        trip.markReady();
                    } else {
                        trip.markPackingFailed();
                    }
                })
        );
    }
}