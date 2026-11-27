package com.threadtrace.lineage.repository;

import com.threadtrace.lineage.domain.LotEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LotRepository extends JpaRepository<LotEntity, UUID> {
    Optional<LotEntity> findByLotNumber(String lotNumber);
    Page<LotEntity> findByBrandTenantId(String brandTenantId, Pageable pageable);
}
