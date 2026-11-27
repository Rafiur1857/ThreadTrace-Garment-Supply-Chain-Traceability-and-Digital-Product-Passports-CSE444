package com.threadtrace.lineage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "lot_lineage_edges")
public class LotLineageEdgeEntity {

    @Id
    private UUID id;

    @Column(name = "parent_lot_id", nullable = false, updatable = false)
    private UUID parentLotId;

    @Column(name = "child_lot_id", nullable = false, updatable = false)
    private UUID childLotId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "process_step", nullable = false, updatable = false, length = 40)
    private String processStep;

    @Column(name = "contributed_mass_kg", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal contributedMassKg;

    @Column(name = "contributed_pieces", nullable = false, updatable = false)
    private Integer contributedPieces;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected LotLineageEdgeEntity() {
    }

    public LotLineageEdgeEntity(
            UUID id,
            UUID parentLotId,
            UUID childLotId,
            UUID eventId,
            String processStep,
            BigDecimal contributedMassKg,
            Integer contributedPieces
    ) {
        this.id = id;
        this.parentLotId = parentLotId;
        this.childLotId = childLotId;
        this.eventId = eventId;
        this.processStep = processStep;
        this.contributedMassKg = contributedMassKg;
        this.contributedPieces = contributedPieces;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getParentLotId() { return parentLotId; }
    public UUID getChildLotId() { return childLotId; }
    public UUID getEventId() { return eventId; }
    public String getProcessStep() { return processStep; }
    public BigDecimal getContributedMassKg() { return contributedMassKg; }
    public Integer getContributedPieces() { return contributedPieces; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
