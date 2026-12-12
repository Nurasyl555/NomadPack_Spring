package kz.nomadpack.rental.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import kz.nomadpack.rental.config.RentalProperties;
import kz.nomadpack.rental.domain.Money;
import org.junit.jupiter.api.Test;

class PaymentGatewayTest {

    private final RentalProperties props = new RentalProperties(
            new RentalProperties.PaymentProperties("simulated", "DECLINE_TEST"),
            new RentalProperties.KafkaProperties(2, 500L)
    );

    @Test
    void simulatedGatewayApprovesNormalTokensAndDeclinesTestTokens() {
        var gateway = new SimulatedPaymentGateway(props);
        UUID expeditionId = UUID.fromString("12345678-1111-1111-1111-111111111111");
        Money amount = Money.of(new BigDecimal("4200.00"));

        var approved = gateway.authorize(expeditionId, amount, "tok_visa_ok");
        assertThat(approved.approved()).isTrue();
        assertThat(approved.reference()).isEqualTo("SIM-12345678");
        assertThat(approved.declineReason()).isNull();

        var nullToken = gateway.authorize(expeditionId, amount, null);
        assertThat(nullToken.approved()).isTrue();

        var declinedExact = gateway.authorize(expeditionId, amount, "decline_test");
        assertThat(declinedExact.approved()).isFalse();
        assertThat(declinedExact.declineReason()).isEqualTo("PAYMENT_DECLINED");

        var declinedPrefix = gateway.authorize(expeditionId, amount, "fail_insufficient_funds");
        assertThat(declinedPrefix.approved()).isFalse();
        assertThat(declinedPrefix.declineReason()).isEqualTo("PAYMENT_DECLINED");
    }

    @Test
    void stubGatewayRespectsConfiguredDeclineToken() {
        var gateway = new StubPaymentGateway(props);
        UUID expeditionId = UUID.fromString("abcdef12-1111-1111-1111-111111111111");
        Money amount = Money.of(new BigDecimal("1500.00"));

        var approved = gateway.authorize(expeditionId, amount, "FAIL_ONLY_IN_SIMULATED");
        assertThat(approved.approved()).isTrue();
        assertThat(approved.reference()).isEqualTo("STUB-ABCDEF12");

        var declined = gateway.authorize(expeditionId, amount, "DECLINE_TEST");
        assertThat(declined.approved()).isFalse();
        assertThat(declined.declineReason()).isEqualTo("PAYMENT_DECLINED");
    }
}
