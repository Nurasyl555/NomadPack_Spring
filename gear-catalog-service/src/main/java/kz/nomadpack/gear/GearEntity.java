package kz.nomadpack.gear;

import jakarta.persistence.*;
import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

@Entity
@Table(name = "gear_item")
class GearEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String category;
    private int weightGrams;
    @Column(name = "min_temperature_c")
    private int minTemperatureC;
    private BigDecimal rentalPrice;
    @Enumerated(EnumType.STRING)
    private GearDetails.Season season;
    @Enumerated(EnumType.STRING)
    private GearDetails.WaterproofRating waterproofRating;
    private BigDecimal volumeLiters;
    private int wearPercent;

    @org.hibernate.annotations.Formula("(select coalesce(sum(r.quantity), 0) from packed_gear r where r.gear_item_id = id)")
    private long reservedQuantity;

    @Column(insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private int availableQuantity;

    protected GearEntity() {}

    void update(GearDetails details) {
        name = details.name().trim();
        category = details.category();
        weightGrams = details.weightGrams();
        minTemperatureC = details.minTemperatureC();
        rentalPrice = details.rentalPrice();
        season = details.season();
        waterproofRating = details.waterproofRating();
        volumeLiters = details.volumeLiters();
        wearPercent = details.wearPercent();
    }

    record Item(long id, long reservedQuantity, int availableQuantity, @JsonUnwrapped GearDetails details) {}

    Item toItem() {
        return new Item(id, reservedQuantity, availableQuantity, new GearDetails(name, category, weightGrams, minTemperatureC,
                rentalPrice, season, waterproofRating, volumeLiters, wearPercent));
    }
}
