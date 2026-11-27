package com.threadtrace.lineage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Requirement FR2 & FR10: Immutable lot event linked in a per-lot SHA-256 hash chain.
 * Once persisted, rows in lot_events are never updated or deleted; corrections are new events.
 */
@Entity
@Table(name = "lot_events")
public class LotEventEntity {

    @Id
    private UUID id;

    @Column(name = "lot_id", nullable = false, updatable = false)
    private UUID lotId;

    @Column(name = "sequence_no", nullable = false, updatable = false)
    private Integer sequenceNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 32)
    private LotEventType eventType;

    @Column(name = "process_step", nullable = false, updatable = false, length = 40)
    private String processStep;

    @Column(name = "facility_id", nullable = false, updatable = false)
    private UUID facilityId;

    @Column(name = "production_line_id", updatable = false)
    private UUID productionLineId;

    @Column(name = "input_quantity", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal inputQuantity;

    @Column(name = "output_quantity", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal outputQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_of_measure", nullable = false, updatable = false, length = 20)
    private UnitOfMeasure unitOfMeasure;

    @Column(name = "input_mass_kg", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal inputMassKg;

    @Column(name = "output_mass_kg", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal outputMassKg;

    @Column(name = "output_pieces", nullable = false, updatable = false)
    private Integer outputPieces;

    @Column(name = "water_liters", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal waterLiters;

    @Column(name = "energy_kwh", nullable = false, updatable = false, precision = 14, scale = 4)
    private BigDecimal energyKwh;

    @Column(name = "notes", updatable = false, length = 500)
    private String notes;

    @Column(name = "prev_event_hash", nullable = false, updatable = false, length = 64)
    private String prevEventHash;

    @Column(name = "event_hash", nullable = false, updatable = false, length = 64)
    private String eventHash;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private OffsetDateTime occurredAt;

    protected LotEventEntity() {
    }

    public LotEventEntity(
            UUID id,
            UUID lotId,
            Integer sequenceNo,
            LotEventType eventType,
            String processStep,
            UUID facilityId,
            UUID productionLineId,
            BigDecimal inputQuantity,
            BigDecimal outputQuantity,
            UnitOfMeasure unitOfMeasure,
            BigDecimal inputMassKg,
            BigDecimal outputMassKg,
            Integer outputPieces,
            BigDecimal waterLiters,
            BigDecimal energyKwh,
            String notes,
            String prevEventHash,
            String eventHash,
            OffsetDateTime occurredAt
    ) {
        this.id = id;
        this.lotId = lotId;
        this.sequenceNo = sequenceNo;
        this.eventType = eventType;
        this.processStep = processStep;
        this.facilityId = facilityId;
        this.productionLineId = productionLineId;
        this.inputQuantity = inputQuantity;
        this.outputQuantity = outputQuantity;
        this.unitOfMeasure = unitOfMeasure;
        this.inputMassKg = inputMassKg;
        this.outputMassKg = outputMassKg;
        this.outputPieces = outputPieces;
        this.waterLiters = waterLiters;
        this.energyKwh = energyKwh;
        this.notes = notes;
        this.prevEventHash = prevEventHash;
        this.eventHash = eventHash;
        this.occurredAt = occurredAt;
    }

    public UUID getId() { return id; }
    public UUID getLotId() { return lotId; }
    public Integer getSequenceNo() { return sequenceNo; }
    public LotEventType getEventType() { return eventType; }
    public String getProcessStep() { return processStep; }
    public UUID getFacilityId() { return facilityId; }
    public UUID getProductionLineId() { return productionLineId; }
    public BigDecimal getInputQuantity() { return inputQuantity; }
    public BigDecimal getOutputQuantity() { return outputQuantity; }
    public UnitOfMeasure getUnitOfMeasure() { return unitOfMeasure; }
    public BigDecimal getInputMassKg() { return inputMassKg; }
    public BigDecimal getOutputMassKg() { return outputMassKg; }
    public Integer getOutputPieces() { return outputPieces; }
    public BigDecimal getWaterLiters() { return waterLiters; }
    public BigDecimal getEnergyKwh() { return energyKwh; }
    public String getNotes() { return notes; }
    public String getPrevEventHash() { return prevEventHash; }
    public String getEventHash() { return eventHash; }
    public OffsetDateTime getOccurredAt() { return occurredAt; }
}
