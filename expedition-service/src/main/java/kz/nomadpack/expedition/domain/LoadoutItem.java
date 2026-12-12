package kz.nomadpack.expedition.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;
import kz.nomadpack.expedition.client.CatalogClient;

@Entity
@Table(name = "loadout_item")
public class LoadoutItem {
    public enum Source { OWNED, RENTAL }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false, updatable = false)
    private ExpeditionTrip trip;
    @Column(name = "gear_item_id")
    private long gearItemId;
    private String name;
    private String category;
    @Column(name = "weight_grams")
    private int weightGrams;
    @Column(name = "min_temperature_c")
    private int minTemperatureC;
    @Column(name = "rental_price")
    private BigDecimal rentalPrice;
    private int quantity;
    @Enumerated(EnumType.STRING)
    private Source source;

    protected LoadoutItem() {}

    public LoadoutItem(ExpeditionTrip trip, CatalogClient.GearInfo gear, int quantity, Source source) {
        this.trip = trip;
        this.gearItemId = gear.id();
        this.name = gear.name();
        this.category = gear.category();
        this.weightGrams = gear.weightGrams();
        this.minTemperatureC = gear.minTemperatureC();
        this.rentalPrice = gear.rentalPrice();
        this.quantity = quantity;
        this.source = source;
    }

    public UUID getId() { return id; }
    public long getGearItemId() { return gearItemId; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public int getWeightGrams() { return weightGrams; }
    public int getMinTemperatureC() { return minTemperatureC; }
    public BigDecimal getRentalPrice() { return rentalPrice; }
    public int getQuantity() { return quantity; }
    public Source getSource() { return source; }
}