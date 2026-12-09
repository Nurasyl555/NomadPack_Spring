package kz.nomadpack.rental.persistence;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "rental_order_line")
public class RentalOrderLineEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private RentalOrderEntity order;

    @Column(name = "gear_item_id", nullable = false)
    private long gearItemId;

    @Column(name = "gear_name", nullable = false, length = 160)
    private String gearName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    protected RentalOrderLineEntity() {}

    public RentalOrderLineEntity(
            UUID id,
            long gearItemId,
            String gearName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {
        this.id = id;
        this.gearItemId = gearItemId;
        this.gearName = gearName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.lineTotal = lineTotal;
    }

    void setOrder(RentalOrderEntity order) {
        this.order = order;
    }

    public UUID getId() { return id; }
    public long getGearItemId() { return gearItemId; }
    public String getGearName() { return gearName; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
