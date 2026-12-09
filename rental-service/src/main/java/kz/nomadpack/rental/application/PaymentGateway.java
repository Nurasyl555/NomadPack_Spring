package kz.nomadpack.rental.application;

import java.util.UUID;
import kz.nomadpack.rental.domain.Money;

public interface PaymentGateway {

    PaymentResult authorize(UUID expeditionId, Money amount, String paymentToken);

    record PaymentResult(boolean approved, String reference, String declineReason) {
        public static PaymentResult success(String reference) {
            return new PaymentResult(true, reference, null);
        }

        public static PaymentResult declined(String reason) {
            return new PaymentResult(false, null, reason);
        }
    }
}
