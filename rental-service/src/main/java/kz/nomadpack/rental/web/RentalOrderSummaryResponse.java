package kz.nomadpack.rental.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import kz.nomadpack.rental.domain.RentalStatus;

public record RentalOrderSummaryResponse(
        UUID id,
        UUID expeditionId,
        UUID ownerId,
        RentalStatus status,
        BigDecimal budgetLimit,
        BigDecimal totalAmount,
        String rejectionReason,
        Instant createdAt
) {}
