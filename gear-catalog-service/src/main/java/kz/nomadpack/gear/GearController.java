package kz.nomadpack.gear;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GearController {
    private final Map<Long, GearItem> catalog = Map.of(
            1L, new GearItem(1, "Зимний спальник", "SLEEPING_BAG", 1800, -15, new BigDecimal("2500.00")));

    @GetMapping("/api/v1/gear/{id}")
    public ResponseEntity<GearItem> findById(@PathVariable("id") long id) {
        return ResponseEntity.of(Optional.ofNullable(catalog.get(id)));
    }

    public record GearItem(long id, String name, String category, int weightGrams,
                           int minTemperatureC, BigDecimal rentalPrice) {}
}
