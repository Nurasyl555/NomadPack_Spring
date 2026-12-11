package kz.nomadpack.gear.persistence;

import kz.nomadpack.gear.domain.GearEntity;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface GearRepository extends JpaRepository<GearEntity, Long>, JpaSpecificationExecutor<GearEntity> {
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<GearEntity> findLockedById(long id);
}
