package kz.nomadpack.rental.web;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import jakarta.persistence.criteria.Predicate;
import kz.nomadpack.rental.domain.RentalStatus;
import kz.nomadpack.rental.persistence.RentalOrderEntity;
import org.springframework.data.jpa.domain.Specification;

public record RentalSearchFilter(
        RentalStatus status,
        UUID expeditionId,
        @PositiveOrZero BigDecimal minTotal,
        @PositiveOrZero BigDecimal maxTotal,
        @PositiveOrZero Integer page,
        @Min(1) @Max(100) Integer size
) {
    @AssertTrue(message = "minTotal must not exceed maxTotal")
    public boolean isTotalRangeValid() {
        return minTotal == null || maxTotal == null || minTotal.compareTo(maxTotal) <= 0;
    }

    public Specification<RentalOrderEntity> toSpecification(UUID scopedOwnerId) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (scopedOwnerId != null) {
                predicates.add(cb.equal(root.get("ownerId"), scopedOwnerId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (expeditionId != null) {
                predicates.add(cb.equal(root.get("expeditionId"), expeditionId));
            }
            if (minTotal != null) {
                predicates.add(cb.ge(root.get("totalAmount"), minTotal));
            }
            if (maxTotal != null) {
                predicates.add(cb.le(root.get("totalAmount"), maxTotal));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
