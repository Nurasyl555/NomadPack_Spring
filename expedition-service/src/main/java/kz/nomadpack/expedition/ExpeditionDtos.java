package kz.nomadpack.expedition;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

final class ExpeditionDtos {
    private ExpeditionDtos() {}

    record TripRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 160) String destination,
            @NotNull ExpeditionTrip.Season season,
            @NotNull @Min(-100) @Max(60) Integer minTemperatureC,
            @NotNull @Positive Integer maxWeightGrams,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal budget) {}

    record LoadoutRequest(
            @NotNull @Positive Long gearItemId,
            @NotNull LoadoutItem.Source source,
            @Min(1) @Max(20) Integer quantity) {
        int quantityOrOne() { return quantity == null ? 1 : quantity; }
    }

    record TripSummary(UUID id, String name, String destination, ExpeditionTrip.Season season,
                       int minTemperatureC, int maxWeightGrams, BigDecimal budget,
                       ExpeditionTrip.Status status, boolean favorite) {
        static TripSummary from(ExpeditionTrip t) {
            return new TripSummary(t.getId(), t.getName(), t.getDestination(), t.getSeason(),
                    t.getMinTemperatureC(), t.getMaxWeightGrams(), t.getBudget(), t.getStatus(), t.isFavorite());
        }
    }

    record LoadoutView(UUID id, long gearItemId, String name, String category, int weightGrams,
                       int minTemperatureC, BigDecimal rentalPrice, int quantity, LoadoutItem.Source source) {
        static LoadoutView from(LoadoutItem i) {
            return new LoadoutView(i.getId(), i.getGearItemId(), i.getName(), i.getCategory(), i.getWeightGrams(),
                    i.getMinTemperatureC(), i.getRentalPrice(), i.getQuantity(), i.getSource());
        }
    }

    record TripView(UUID id, UUID ownerId, String name, String destination, ExpeditionTrip.Season season,
                    int minTemperatureC, int maxWeightGrams, BigDecimal budget, ExpeditionTrip.Status status,
                    boolean favorite, int totalWeightGrams, long version, List<LoadoutView> loadout) {
        static TripView from(ExpeditionTrip t) {
            return new TripView(t.getId(), t.getOwnerId(), t.getName(), t.getDestination(), t.getSeason(),
                    t.getMinTemperatureC(), t.getMaxWeightGrams(), t.getBudget(), t.getStatus(), t.isFavorite(),
                    t.totalWeightGrams(), t.getVersion(), t.getLoadout().stream().map(LoadoutView::from).toList());
        }
    }
    record SurvivalCheck(boolean passed, int totalWeightGrams, int maxWeightGrams,
                         List<String> issues) {}
    record ConfirmRequest(@NotBlank String paymentToken) {}
}
