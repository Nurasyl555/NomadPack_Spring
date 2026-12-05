package kz.nomadpack.gear;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface GearRepository extends JpaRepository<GearEntity, Long>, JpaSpecificationExecutor<GearEntity> {}
