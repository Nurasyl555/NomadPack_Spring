package kz.nomadpack.expedition.web;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.domain.LoadoutItem;

public final class ExpeditionDtos {
    private ExpeditionDtos() {}

    public record TripRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 160) String destination,
            @NotNull ExpeditionTrip.Season season,
            @NotNull @Min(-100) @Max(60) Integer minTemperatureC,
            @NotNull @Positive Integer maxWeightGrams,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal budget) {}

    public record LoadoutRequest(
            @NotNull @Positive Long gearItemId,
            @NotNull LoadoutItem.Source source,
            @Min(1) @Max(20) Integer quantity) {
        public int quantityOrOne() { return quantity == null ? 1 : quantity; }
    }

    public record TripSummary(UUID id, String name, String destination, ExpeditionTrip.Season season,
                              int minTemperatureC, int maxWeightGrams, BigDecimal budget,
                              ExpeditionTrip.Status status, boolean favorite) {}

    public record LoadoutView(UUID id, long gearItemId, String name, String category, int weightGrams,
                              int minTemperatureC, BigDecimal rentalPrice, int quantity,
                              LoadoutItem.Source source) {}

    public record TripView(UUID id, UUID ownerId, String name, String destination, ExpeditionTrip.Season season,
                           int minTemperatureC, int maxWeightGrams, BigDecimal budget,
                           ExpeditionTrip.Status status, boolean favorite, int totalWeightGrams, long version,
                           List<LoadoutView> loadout) {}

    public record SurvivalCheck(boolean passed, int totalWeightGrams, int maxWeightGrams,
                                List<String> issues) {}

    public record ConfirmRequest(@NotBlank String paymentToken) {}
}