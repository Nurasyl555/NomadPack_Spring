package kz.nomadpack.common.events;

import java.math.BigDecimal;

public record RentalItemRequest(
        long gearItemId,
        String gearName,
        int quantity,
        BigDecimal unitPrice
) {}
