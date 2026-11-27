package com.threadtrace.party.repository;

import com.threadtrace.party.domain.FacilityEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FacilityRepository extends JpaRepository<FacilityEntity, UUID> {
    Optional<FacilityEntity> findByFacilityCode(String facilityCode);
    Page<FacilityEntity> findByPartyId(UUID partyId, Pageable pageable);
}
