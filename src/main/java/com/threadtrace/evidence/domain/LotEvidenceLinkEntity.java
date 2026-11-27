package com.threadtrace.evidence.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "lot_evidence_links")
public class LotEvidenceLinkEntity {

    @Id
    private UUID id;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Column(name = "evidence_id", nullable = false)
    private UUID evidenceId;

    @Column(name = "linked_at", nullable = false)
    private OffsetDateTime linkedAt;

    protected LotEvidenceLinkEntity() {
    }

    public LotEvidenceLinkEntity(UUID id, UUID lotId, UUID evidenceId) {
        this.id = id;
        this.lotId = lotId;
        this.evidenceId = evidenceId;
        this.linkedAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getLotId() { return lotId; }
    public UUID getEvidenceId() { return evidenceId; }
    public OffsetDateTime getLinkedAt() { return linkedAt; }
}
