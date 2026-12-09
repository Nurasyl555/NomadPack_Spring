package kz.nomadpack.rental.application;

import java.util.UUID;
import kz.nomadpack.rental.config.RentalProperties;
import kz.nomadpack.rental.domain.Money;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "nomadpack.rental.payment.mode", havingValue = "simulated", matchIfMissing = true)
public class SimulatedPaymentGateway implements PaymentGateway {

    private final RentalProperties properties;

    public SimulatedPaymentGateway(RentalProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentResult authorize(UUID expeditionId, Money amount, String paymentToken) {
        String declineToken = properties.payment().declineToken();
        if (paymentToken != null
                && (paymentToken.equalsIgnoreCase(declineToken)
                || paymentToken.toUpperCase().startsWith("FAIL"))) {
            return PaymentResult.declined("PAYMENT_DECLINED");
        }
        String reference = "SIM-" + expeditionId.toString().substring(0, 8).toUpperCase();
        return PaymentResult.success(reference);
    }
}
