package com.threadtrace.lineage.repository;

import com.threadtrace.lineage.domain.LotEventEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LotEventRepository extends JpaRepository<LotEventEntity, UUID> {
    List<LotEventEntity> findByLotIdOrderBySequenceNoAsc(UUID lotId);
    Page<LotEventEntity> findByLotId(UUID lotId, Pageable pageable);
    int countByLotId(UUID lotId);
}
