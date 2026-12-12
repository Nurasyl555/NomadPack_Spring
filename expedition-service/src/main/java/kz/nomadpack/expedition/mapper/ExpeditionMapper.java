package kz.nomadpack.expedition.mapper;

import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.domain.LoadoutItem;
import kz.nomadpack.expedition.web.ExpeditionDtos.LoadoutView;
import kz.nomadpack.expedition.web.ExpeditionDtos.TripSummary;
import kz.nomadpack.expedition.web.ExpeditionDtos.TripView;

public final class ExpeditionMapper {
    private ExpeditionMapper() {}

    public static TripView toView(ExpeditionTrip t) {
        return new TripView(t.getId(), t.getOwnerId(), t.getName(), t.getDestination(), t.getSeason(),
                t.getMinTemperatureC(), t.getMaxWeightGrams(), t.getBudget(), t.getStatus(), t.isFavorite(),
                t.totalWeightGrams(), t.getVersion(),
                t.getLoadout().stream().map(ExpeditionMapper::toView).toList());
    }

    public static LoadoutView toView(LoadoutItem i) {
        return new LoadoutView(i.getId(), i.getGearItemId(), i.getName(), i.getCategory(), i.getWeightGrams(),
                i.getMinTemperatureC(), i.getRentalPrice(), i.getQuantity(), i.getSource());
    }

    public static TripSummary toSummary(ExpeditionTrip t) {
        return new TripSummary(t.getId(), t.getName(), t.getDestination(), t.getSeason(),
                t.getMinTemperatureC(), t.getMaxWeightGrams(), t.getBudget(), t.getStatus(), t.isFavorite());
    }
}