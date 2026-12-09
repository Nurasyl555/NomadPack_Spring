package kz.nomadpack.expedition;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "loadout_item")
class LoadoutItem {
    enum Source { OWNED, RENTAL }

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

    LoadoutItem(ExpeditionTrip trip, CatalogClient.GearInfo gear, int quantity, Source source) {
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

    UUID getId() { return id; }
    long getGearItemId() { return gearItemId; }
    String getName() { return name; }
    String getCategory() { return category; }
    int getWeightGrams() { return weightGrams; }
    int getMinTemperatureC() { return minTemperatureC; }
    BigDecimal getRentalPrice() { return rentalPrice; }
    int getQuantity() { return quantity; }
    Source getSource() { return source; }
}
