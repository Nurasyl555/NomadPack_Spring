package kz.nomadpack.gear;

import org.springframework.data.repository.Repository;

import java.util.Optional;

interface GearRepository extends Repository<GearEntity, Long> {
    Optional<GearEntity> findById(Long id);
}
