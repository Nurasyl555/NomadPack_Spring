package kz.nomadpack.rental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RentalDomainTest {

    @Test
    void moneyNormalizesScaleAndRejectsNegativeValues() {
        var price = Money.of(new BigDecimal("1250.5"));
        assertThat(price.amount()).isEqualByComparingTo("1250.50");
        assertThat(price.multiply(2).amount()).isEqualByComparingTo("2501.00");

        assertThatThrownBy(() -> Money.of(new BigDecimal("-1.00")))
                .isInstanceOf(InvalidRentalRequestException.class);
    }

    @Test
    void createConfirmedCalculatesLineTotalsAndEnforcesBudgetLimit() {
        var lines = List.of(
                RentalOrderLine.create(1L, "Зимний спальник", 2, Money.of(new BigDecimal("4200"))),
                RentalOrderLine.create(2L, "Палатка", 1, Money.of(new BigDecimal("5800")))
        );

        var order = RentalOrder.createConfirmed(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Money.of(new BigDecimal("15000")),
                "tok_ok",
                "SIM-123",
                lines,
                Instant.now()
        );

        assertThat(order.getStatus()).isEqualTo(RentalStatus.CONFIRMED);
        assertThat(order.getTotalAmount().amount()).isEqualByComparingTo("14200.00");

        assertThatThrownBy(() -> RentalOrder.createConfirmed(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Money.of(new BigDecimal("10000")),
                "tok_ok",
                "SIM-123",
                lines,
                Instant.now()
        )).isInstanceOf(InvalidRentalStateException.class);
    }

    @Test
    void cancelAllowedOnlyFromConfirmedState() {
        var lines = List.of(RentalOrderLine.create(1L, "Кошки альпинистские", 1, Money.of(new BigDecimal("3000"))));
        var confirmed = RentalOrder.createConfirmed(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Money.of(new BigDecimal("5000")),
                "tok_ok",
                "SIM-001",
                lines,
                Instant.now()
        );

        confirmed.cancel(Instant.now());
        assertThat(confirmed.getStatus()).isEqualTo(RentalStatus.CANCELLED);

        assertThatThrownBy(() -> confirmed.cancel(Instant.now()))
                .isInstanceOf(InvalidRentalStateException.class);

        var rejected = RentalOrder.createRejected(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Money.of(new BigDecimal("1000")),
                "DECLINE_TEST",
                "PAYMENT_DECLINED",
                lines,
                Instant.now()
        );
        assertThatThrownBy(() -> rejected.cancel(Instant.now()))
                .isInstanceOf(InvalidRentalStateException.class);
    }
}
