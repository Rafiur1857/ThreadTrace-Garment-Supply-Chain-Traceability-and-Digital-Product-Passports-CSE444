package com.threadtrace.lineage.repository;

import com.threadtrace.lineage.domain.LotLineageEdgeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LotLineageEdgeRepository extends JpaRepository<LotLineageEdgeEntity, UUID> {
    List<LotLineageEdgeEntity> findByChildLotId(UUID childLotId);
    List<LotLineageEdgeEntity> findByParentLotId(UUID parentLotId);
}
