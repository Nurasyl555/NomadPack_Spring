package kz.nomadpack.rental.persistence;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface RentalOrderRepository extends JpaRepository<RentalOrderEntity, UUID>, JpaSpecificationExecutor<RentalOrderEntity> {

    @EntityGraph(attributePaths = "lines")
    Optional<RentalOrderEntity> findWithLinesById(UUID id);

    @EntityGraph(attributePaths = "lines")
    Optional<RentalOrderEntity> findWithLinesByExpeditionId(UUID expeditionId);

    @Query("""
            SELECT
                COUNT(r) AS totalOrders,
                COALESCE(SUM(CASE WHEN r.status = kz.nomadpack.rental.domain.RentalStatus.CONFIRMED THEN 1 ELSE 0 END), 0) AS confirmedOrders,
                COALESCE(SUM(CASE WHEN r.status = kz.nomadpack.rental.domain.RentalStatus.REJECTED THEN 1 ELSE 0 END), 0) AS rejectedOrders,
                COALESCE(SUM(CASE WHEN r.status = kz.nomadpack.rental.domain.RentalStatus.CANCELLED THEN 1 ELSE 0 END), 0) AS cancelledOrders,
                COALESCE(SUM(CASE WHEN r.status = kz.nomadpack.rental.domain.RentalStatus.CONFIRMED THEN r.totalAmount ELSE 0 END), 0) AS totalConfirmedRevenue
            FROM RentalOrderEntity r
            """)
    RentalStatsProjection fetchStats();

    interface RentalStatsProjection {
        long getTotalOrders();
        long getConfirmedOrders();
        long getRejectedOrders();
        long getCancelledOrders();
        BigDecimal getTotalConfirmedRevenue();
    }
}
