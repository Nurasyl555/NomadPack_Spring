package kz.nomadpack.common.events;

import java.time.Instant;
import java.util.UUID;

public record RentalRejectedEvent(
        String eventType,
        UUID eventId,
        Instant occurredAt,
        String correlationId,
        UUID expeditionId,
        String reason
) {
    public static final String TOPIC = "rental.provisioning.results";
    public static final String EVENT_TYPE = "RENTAL_REJECTED";

    public static RentalRejectedEvent of(
            UUID eventId,
            Instant occurredAt,
            String correlationId,
            UUID expeditionId,
            String reason) {
        return new RentalRejectedEvent(EVENT_TYPE, eventId, occurredAt, correlationId, expeditionId, reason);
    }
}
