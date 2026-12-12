package kz.nomadpack.gear.application;

import kz.nomadpack.gear.domain.GearDetails;
import kz.nomadpack.gear.domain.GearEntity;

import java.math.BigDecimal;
import java.util.ArrayList;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.*;
import org.springframework.data.jpa.domain.Specification;

public record GearSearch(String category, @PositiveOrZero Integer maxWeightGrams, GearDetails.Season season,
                  GearDetails.WaterproofRating waterproofRating, @PositiveOrZero BigDecimal minPrice,
                  @PositiveOrZero BigDecimal maxPrice, @PositiveOrZero Integer page, @Min(1) @Max(100) Integer size) {
    @AssertTrue(message = "minPrice must not exceed maxPrice")
    public boolean isRangeValid() {
        return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
    }

    Specification<GearEntity> specification() {
        return (gear, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (category != null) predicates.add(cb.equal(gear.get("category"), category));
            if (maxWeightGrams != null) predicates.add(cb.le(gear.get("weightGrams"), maxWeightGrams));
            if (season != null) predicates.add(cb.equal(gear.get("season"), season));
            if (waterproofRating != null) predicates.add(cb.equal(gear.get("waterproofRating"), waterproofRating));
            if (minPrice != null) predicates.add(cb.ge(gear.get("rentalPrice"), minPrice));
            if (maxPrice != null) predicates.add(cb.le(gear.get("rentalPrice"), maxPrice));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
