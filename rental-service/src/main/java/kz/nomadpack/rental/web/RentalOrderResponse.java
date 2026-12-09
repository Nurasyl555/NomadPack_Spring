package kz.nomadpack.rental.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.rental.domain.RentalStatus;

public record RentalOrderResponse(
        UUID id,
        UUID expeditionId,
        UUID ownerId,
        RentalStatus status,
        BigDecimal budgetLimit,
        BigDecimal totalAmount,
        String paymentReference,
        String rejectionReason,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        List<RentalOrderLineResponse> lines
) {
    public record RentalOrderLineResponse(
            UUID id,
            long gearItemId,
            String gearName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    ) {}
}
