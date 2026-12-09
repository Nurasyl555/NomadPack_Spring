package kz.nomadpack.rental.domain;

import java.util.Objects;
import java.util.UUID;

public record RentalOrderLine(
        UUID id,
        long gearItemId,
        String gearName,
        int quantity,
        Money unitPrice,
        Money lineTotal
) {
    public RentalOrderLine {
        Objects.requireNonNull(id, "Line id must not be null");
        if (gearItemId <= 0) {
            throw new InvalidRentalRequestException("gearItemId must be positive");
        }
        if (gearName == null || gearName.isBlank()) {
            throw new InvalidRentalRequestException("gearName must not be blank");
        }
        if (quantity <= 0) {
            throw new InvalidRentalRequestException("quantity must be at least 1");
        }
        Objects.requireNonNull(unitPrice, "unitPrice must not be null");
        Objects.requireNonNull(lineTotal, "lineTotal must not be null");
        gearName = gearName.trim();
    }

    public static RentalOrderLine create(long gearItemId, String gearName, int quantity, Money unitPrice) {
        return new RentalOrderLine(
                UUID.randomUUID(),
                gearItemId,
                gearName,
                quantity,
                unitPrice,
                unitPrice.multiply(quantity)
        );
    }
}
