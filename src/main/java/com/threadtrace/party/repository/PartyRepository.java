package com.threadtrace.party.repository;

import com.threadtrace.party.domain.PartyEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PartyRepository extends JpaRepository<PartyEntity, UUID> {
    Optional<PartyEntity> findByPartyCode(String partyCode);
    Page<PartyEntity> findByBrandTenantId(String brandTenantId, Pageable pageable);
}
