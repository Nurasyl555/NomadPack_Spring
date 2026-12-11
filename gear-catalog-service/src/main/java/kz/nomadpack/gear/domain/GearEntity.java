package kz.nomadpack.gear.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

@Entity
@Table(name = "gear_item")
public class GearEntity {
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

    @OneToMany(mappedBy = "gear")
    private List<WardrobeItemEntity> wardrobeItems = new ArrayList<>();

    public Long getId() { return id; }
    public String getName() { return name; }

    protected GearEntity() {}

    public GearEntity(GearDetails details) { update(details); }

    public void update(GearDetails details) {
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

    public record Item(long id, long reservedQuantity, int availableQuantity, @JsonUnwrapped GearDetails details) {}

    public Item toItem() {
        return new Item(id, reservedQuantity, availableQuantity, new GearDetails(name, category, weightGrams, minTemperatureC,
                rentalPrice, season, waterproofRating, volumeLiters, wearPercent));
    }
}
