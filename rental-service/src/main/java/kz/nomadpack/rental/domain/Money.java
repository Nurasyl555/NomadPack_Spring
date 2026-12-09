package kz.nomadpack.rental.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Value object representing non-negative monetary amounts normalized to 2 decimal places.
 */
public record Money(BigDecimal amount) {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    public Money {
        Objects.requireNonNull(amount, "Money amount must not be null");
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRentalRequestException("Monetary amount must not be negative");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    public static Money of(BigDecimal value) {
        return new Money(value);
    }

    public Money add(Money other) {
        Objects.requireNonNull(other, "Other money must not be null");
        return new Money(this.amount.add(other.amount));
    }

    public Money multiply(int quantity) {
        if (quantity <= 0) {
            throw new InvalidRentalRequestException("Quantity must be positive");
        }
        return new Money(this.amount.multiply(BigDecimal.valueOf(quantity)));
    }

    public boolean exceeds(Money limit) {
        Objects.requireNonNull(limit, "Limit must not be null");
        return this.amount.compareTo(limit.amount) > 0;
    }
}
