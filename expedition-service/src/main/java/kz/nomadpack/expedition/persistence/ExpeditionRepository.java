package kz.nomadpack.expedition.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ExpeditionRepository extends JpaRepository<ExpeditionTrip, UUID>, JpaSpecificationExecutor<ExpeditionTrip> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ExpeditionTrip t where t.id = :id")
    Optional<ExpeditionTrip> lockForRentalResult(@Param("id") UUID id);

    /** Поход вместе с рюкзаком одним запросом (без N+1). */
    @EntityGraph(attributePaths = "loadout")
    @Query("select t from ExpeditionTrip t where t.id = :id")
    Optional<ExpeditionTrip> findWithLoadout(@Param("id") UUID id);

    /**
     * Для изменений: принудительно увеличивает @Version, даже если менялся только рюкзак
     * (коллекция mappedBy сама версию не поднимает). Так два параллельных изменения не пройдут оба.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select t from ExpeditionTrip t where t.id = :id")
    Optional<ExpeditionTrip> findForUpdate(@Param("id") UUID id);
}