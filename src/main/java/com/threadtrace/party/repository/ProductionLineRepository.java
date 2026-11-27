package com.threadtrace.party.repository;

import com.threadtrace.party.domain.ProductionLineEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProductionLineRepository extends JpaRepository<ProductionLineEntity, UUID> {
    Optional<ProductionLineEntity> findByLineCode(String lineCode);
    Page<ProductionLineEntity> findByFacilityId(UUID facilityId, Pageable pageable);
}
