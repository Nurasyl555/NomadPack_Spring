package kz.nomadpack.gear;

import java.math.BigDecimal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GearController {
    private final GearRepository catalog;

    public GearController(GearRepository catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/v1/gear/{id}")
    public ResponseEntity<GearItem> findById(@PathVariable("id") long id) {
        return ResponseEntity.of(catalog.findById(id).map(GearEntity::toItem));
    }

    public record GearItem(long id, String name, String category, int weightGrams,
                           int minTemperatureC, BigDecimal rentalPrice) {}
}
