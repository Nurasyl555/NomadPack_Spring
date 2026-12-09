package kz.nomadpack.rental.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "nomadpack.rental")
public record RentalProperties(
        PaymentProperties payment,
        KafkaProperties kafka
) {
    public RentalProperties {
        if (payment == null) {
            payment = new PaymentProperties("simulated", "DECLINE_TEST");
        }
        if (kafka == null) {
            kafka = new KafkaProperties(2, 500L);
        }
    }

    public record PaymentProperties(
            @NotBlank String mode,
            @NotBlank String declineToken
    ) {
        public PaymentProperties {
            if (mode == null || mode.isBlank()) mode = "simulated";
            if (declineToken == null || declineToken.isBlank()) declineToken = "DECLINE_TEST";
        }
    }

    public record KafkaProperties(
            @Min(0) int retryAttempts,
            @Min(100) long retryBackoffMs
    ) {}
}
