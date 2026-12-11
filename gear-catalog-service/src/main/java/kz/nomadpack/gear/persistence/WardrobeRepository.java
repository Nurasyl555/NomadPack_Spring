package kz.nomadpack.gear.persistence;

import kz.nomadpack.gear.domain.WardrobeItemEntity;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;

public interface WardrobeRepository extends JpaRepository<WardrobeItemEntity, Long> {
    @EntityGraph(attributePaths = "gear")
    List<WardrobeItemEntity> findByOwnerIdOrderById(UUID ownerId);

    @Modifying
    @Query("delete from WardrobeItemEntity w where w.id = ?1 and w.ownerId = ?2")
    int deleteOwned(long id, UUID ownerId);
}
