package kz.nomadpack.rental.persistence;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.rental.domain.RentalStatus;

@Entity
@Table(name = "rental_order")
public class RentalOrderEntity {

    @Id
    private UUID id;

    @Column(name = "expedition_id", nullable = false, unique = true)
    private UUID expeditionId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RentalStatus status;

    @Column(name = "budget_limit", nullable = false, precision = 12, scale = 2)
    private BigDecimal budgetLimit;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "payment_token", length = 120)
    private String paymentToken;

    @Column(name = "payment_reference", length = 120)
    private String paymentReference;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RentalOrderLineEntity> lines = new ArrayList<>();

    protected RentalOrderEntity() {}

    public RentalOrderEntity(
            UUID id,
            UUID expeditionId,
            UUID ownerId,
            RentalStatus status,
            BigDecimal budgetLimit,
            BigDecimal totalAmount,
            String paymentToken,
            String paymentReference,
            String rejectionReason,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.expeditionId = expeditionId;
        this.ownerId = ownerId;
        this.status = status;
        this.budgetLimit = budgetLimit;
        this.totalAmount = totalAmount;
        this.paymentToken = paymentToken;
        this.paymentReference = paymentReference;
        this.rejectionReason = rejectionReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void addLine(RentalOrderLineEntity line) {
        line.setOrder(this);
        this.lines.add(line);
    }

    public void applyStateChange(RentalStatus status, String rejectionReason, Instant updatedAt) {
        this.status = status;
        this.rejectionReason = rejectionReason;
        this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public UUID getExpeditionId() { return expeditionId; }
    public UUID getOwnerId() { return ownerId; }
    public RentalStatus getStatus() { return status; }
    public BigDecimal getBudgetLimit() { return budgetLimit; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getPaymentToken() { return paymentToken; }
    public String getPaymentReference() { return paymentReference; }
    public String getRejectionReason() { return rejectionReason; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<RentalOrderLineEntity> getLines() { return lines; }
}
