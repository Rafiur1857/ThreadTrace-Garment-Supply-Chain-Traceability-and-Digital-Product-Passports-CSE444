package com.threadtrace.evidence.repository;

import com.threadtrace.evidence.domain.LotEvidenceLinkEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LotEvidenceLinkRepository extends JpaRepository<LotEvidenceLinkEntity, UUID> {
    List<LotEvidenceLinkEntity> findByLotId(UUID lotId);
    List<LotEvidenceLinkEntity> findByEvidenceId(UUID evidenceId);
}
