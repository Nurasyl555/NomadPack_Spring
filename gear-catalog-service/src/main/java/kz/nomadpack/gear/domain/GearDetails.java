package kz.nomadpack.gear.domain;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record GearDetails(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Pattern(regexp = "[A-Z][A-Z_0-9]{0,63}") String category,
        @NotNull @PositiveOrZero Integer weightGrams,
        @NotNull @Min(-100) @Max(100) Integer minTemperatureC,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal rentalPrice,
        @NotNull Season season,
        @NotNull WaterproofRating waterproofRating,
        @NotNull @PositiveOrZero @Digits(integer = 6, fraction = 2) BigDecimal volumeLiters,
        @NotNull @Min(0) @Max(100) Integer wearPercent) {

    public enum Season { WINTER, SUMMER, EXTREME, ALL_SEASON }
    public enum WaterproofRating { NONE, RESISTANT, WATERPROOF }
}
