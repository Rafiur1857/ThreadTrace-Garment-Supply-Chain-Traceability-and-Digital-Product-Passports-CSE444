package com.threadtrace.evidence.repository;

import com.threadtrace.evidence.domain.EvidenceDocumentEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceDocumentRepository extends JpaRepository<EvidenceDocumentEntity, UUID> {
    Optional<EvidenceDocumentEntity> findByCertificateCode(String certificateCode);
    List<EvidenceDocumentEntity> findByValidUntilLessThanEqual(LocalDate thresholdDate);
    Page<EvidenceDocumentEntity> findByPartyId(UUID partyId, Pageable pageable);
}
