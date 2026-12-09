package kz.nomadpack.rental.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class RentalMetrics {

    private final MeterRegistry registry;
    private final Counter confirmedCounter;
    private final Counter cancelledCounter;
    private final DistributionSummary confirmedAmountSummary;

    public RentalMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.confirmedCounter = Counter.builder("nomadpack.rentals.confirmed")
                .description("Number of confirmed expedition gear rental orders")
                .register(registry);
        this.cancelledCounter = Counter.builder("nomadpack.rentals.cancelled")
                .description("Number of cancelled expedition gear rental orders")
                .register(registry);
        this.confirmedAmountSummary = DistributionSummary.builder("nomadpack.rentals.amount")
                .description("Distribution of confirmed rental order amounts")
                .baseUnit("KZT")
                .register(registry);
    }

    public void recordConfirmed(BigDecimal amount) {
        confirmedCounter.increment();
        confirmedAmountSummary.record(amount.doubleValue());
    }

    public void recordRejected(String reason) {
        Counter.builder("nomadpack.rentals.rejected")
                .description("Number of rejected expedition gear rental orders")
                .tag("reason", reason == null || reason.isBlank() ? "UNKNOWN" : reason)
                .register(registry)
                .increment();
    }

    public void recordCancelled() {
        cancelledCounter.increment();
    }
}
