package kz.nomadpack.rental.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * RentalOrder domain aggregate enforcing line calculation, budget invariants,
 * payment verification, and lifecycle transitions.
 */
public class RentalOrder {

    private final UUID id;
    private final UUID expeditionId;
    private final UUID ownerId;
    private RentalStatus status;
    private final Money budgetLimit;
    private final Money totalAmount;
    private final String paymentToken;
    private String paymentReference;
    private String rejectionReason;
    private final List<RentalOrderLine> lines;
    private final Long version;
    private final Instant createdAt;
    private Instant updatedAt;

    public RentalOrder(
            UUID id,
            UUID expeditionId,
            UUID ownerId,
            RentalStatus status,
            Money budgetLimit,
            Money totalAmount,
            String paymentToken,
            String paymentReference,
            String rejectionReason,
            List<RentalOrderLine> lines,
            Long version,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id);
        this.expeditionId = Objects.requireNonNull(expeditionId);
        this.ownerId = Objects.requireNonNull(ownerId);
        this.status = Objects.requireNonNull(status);
        this.budgetLimit = Objects.requireNonNull(budgetLimit);
        this.totalAmount = Objects.requireNonNull(totalAmount);
        this.paymentToken = paymentToken;
        this.paymentReference = paymentReference;
        this.rejectionReason = rejectionReason;
        if (lines == null || lines.isEmpty()) {
            throw new InvalidRentalRequestException("Rental order must contain at least one gear item");
        }
        this.lines = List.copyOf(lines);
        this.version = version;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static Money calculateTotal(List<RentalOrderLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new InvalidRentalRequestException("Rental order must contain at least one gear item");
        }
        return lines.stream()
                .map(RentalOrderLine::lineTotal)
                .reduce(Money.ZERO, Money::add);
    }

    public static RentalOrder createConfirmed(
            UUID expeditionId,
            UUID ownerId,
            Money budgetLimit,
            String paymentToken,
            String paymentReference,
            List<RentalOrderLine> lines,
            Instant now) {
        Money total = calculateTotal(lines);
        if (total.exceeds(budgetLimit)) {
            throw new InvalidRentalStateException("Total amount exceeds expedition budget limit");
        }
        return new RentalOrder(
                UUID.randomUUID(),
                expeditionId,
                ownerId,
                RentalStatus.CONFIRMED,
                budgetLimit,
                total,
                paymentToken,
                paymentReference,
                null,
                lines,
                null,
                now,
                now
        );
    }

    public static RentalOrder createRejected(
            UUID expeditionId,
            UUID ownerId,
            Money budgetLimit,
            String paymentToken,
            String reason,
            List<RentalOrderLine> lines,
            Instant now) {
        Money total = calculateTotal(lines);
        String normalizedReason = (reason == null || reason.isBlank()) ? "PROVISIONING_REJECTED" : reason.trim();
        return new RentalOrder(
                UUID.randomUUID(),
                expeditionId,
                ownerId,
                RentalStatus.REJECTED,
                budgetLimit,
                total,
                paymentToken,
                null,
                normalizedReason,
                lines,
                null,
                now,
                now
        );
    }

    public void cancel(Instant now) {
        if (this.status != RentalStatus.CONFIRMED) {
            throw new InvalidRentalStateException("Only CONFIRMED rental orders can be cancelled; current status: " + this.status);
        }
        this.status = RentalStatus.CANCELLED;
        this.rejectionReason = "CANCELLED_BY_OWNER";
        this.updatedAt = Objects.requireNonNull(now);
    }

    public UUID getId() { return id; }
    public UUID getExpeditionId() { return expeditionId; }
    public UUID getOwnerId() { return ownerId; }
    public RentalStatus getStatus() { return status; }
    public Money getBudgetLimit() { return budgetLimit; }
    public Money getTotalAmount() { return totalAmount; }
    public String getPaymentToken() { return paymentToken; }
    public String getPaymentReference() { return paymentReference; }
    public String getRejectionReason() { return rejectionReason; }
    public List<RentalOrderLine> getLines() { return lines; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
