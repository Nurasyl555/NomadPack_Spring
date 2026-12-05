package kz.nomadpack.gear;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "gear_item")
class GearEntity {
    @Id
    private Long id;
    private String name;
    private String category;
    private int weightGrams;
    @Column(name = "min_temperature_c")
    private int minTemperatureC;
    private BigDecimal rentalPrice;

    protected GearEntity() {}

    GearController.GearItem toItem() {
        return new GearController.GearItem(id, name, category, weightGrams, minTemperatureC, rentalPrice);
    }
}
