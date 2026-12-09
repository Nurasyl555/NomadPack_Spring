package kz.nomadpack.rental.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.logging.CorrelationIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class RentalEventListener {

    private static final Logger log = LoggerFactory.getLogger(RentalEventListener.class);

    private final ObjectMapper json;
    private final RentalService rentalService;

    public RentalEventListener(ObjectMapper json, RentalService rentalService) {
        this.json = json;
        this.rentalService = rentalService;
    }

    @KafkaListener(
            topics = ExpeditionConfirmRequestedEvent.TOPIC,
            groupId = "rental-service",
            containerFactory = "rentalKafkaListenerContainerFactory"
    )
    public void onExpeditionConfirmRequested(String payload) throws Exception {
        ExpeditionConfirmRequestedEvent event = json.readValue(payload, ExpeditionConfirmRequestedEvent.class);
        if (event.expeditionId() == null
                || event.userId() == null
                || event.tripBudget() == null
                || event.rentalItems() == null
                || event.rentalItems().isEmpty()) {
            throw new IllegalArgumentException("Malformed ExpeditionConfirmRequestedEvent: missing required fields");
        }

        if (event.correlationId() != null && !event.correlationId().isBlank()) {
            MDC.put(CorrelationIdFilter.MDC_KEY, event.correlationId());
        }
        try {
            log.info("Consumed ExpeditionConfirmRequestedEvent for expeditionId={}", event.expeditionId());
            rentalService.processExpeditionConfirm(event);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
