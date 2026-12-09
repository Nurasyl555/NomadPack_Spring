package kz.nomadpack.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RentalConfirmedEvent(
        String eventType,
        UUID eventId,
        Instant occurredAt,
        String correlationId,
        UUID expeditionId,
        UUID rentalOrderId,
        BigDecimal totalCharged,
        List<RentalItemRequest> reservedItems
) {
    public static final String TOPIC = "rental.provisioning.results";
    public static final String EVENT_TYPE = "RENTAL_CONFIRMED";

    public static RentalConfirmedEvent of(
            UUID eventId,
            Instant occurredAt,
            String correlationId,
            UUID expeditionId,
            UUID rentalOrderId,
            BigDecimal totalCharged,
            List<RentalItemRequest> reservedItems) {
        return new RentalConfirmedEvent(
                EVENT_TYPE, eventId, occurredAt, correlationId, expeditionId, rentalOrderId, totalCharged, reservedItems);
    }
}
