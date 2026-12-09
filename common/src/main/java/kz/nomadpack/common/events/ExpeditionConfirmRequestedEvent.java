package kz.nomadpack.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ExpeditionConfirmRequestedEvent(
        UUID eventId,
        Instant occurredAt,
        String correlationId,
        UUID expeditionId,
        UUID userId,
        BigDecimal tripBudget,
        String paymentToken,
        List<RentalItemRequest> rentalItems
) {
    public static final String TOPIC = "expedition.confirm.requested";
}
