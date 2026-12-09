package kz.nomadpack.rental.application;

import java.util.UUID;
import kz.nomadpack.rental.config.RentalProperties;
import kz.nomadpack.rental.domain.Money;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "nomadpack.rental.payment.mode", havingValue = "stub")
public class StubPaymentGateway implements PaymentGateway {

    private final RentalProperties properties;

    public StubPaymentGateway(RentalProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentResult authorize(UUID expeditionId, Money amount, String paymentToken) {
        if (paymentToken != null && paymentToken.equalsIgnoreCase(properties.payment().declineToken())) {
            return PaymentResult.declined("PAYMENT_DECLINED");
        }
        return PaymentResult.success("STUB-" + expeditionId.toString().substring(0, 8).toUpperCase());
    }
}
