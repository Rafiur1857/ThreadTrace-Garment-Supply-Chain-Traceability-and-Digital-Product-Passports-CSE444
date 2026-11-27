package com.threadtrace.party.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "production_lines")
public class ProductionLineEntity {

    @Id
    private UUID id;

    @Column(name = "facility_id", nullable = false)
    private UUID facilityId;

    @Column(name = "line_code", nullable = false, unique = true, length = 64)
    private String lineCode;

    @Column(name = "process_type", nullable = false, length = 40)
    private String processType;

    @Column(name = "daily_capacity_pieces", nullable = false)
    private Integer dailyCapacityPieces;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ProductionLineEntity() {
    }

    public ProductionLineEntity(
            UUID id,
            UUID facilityId,
            String lineCode,
            String processType,
            Integer dailyCapacityPieces
    ) {
        this.id = id;
        this.facilityId = facilityId;
        this.lineCode = lineCode;
        this.processType = processType;
        this.dailyCapacityPieces = dailyCapacityPieces;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getFacilityId() { return facilityId; }
    public String getLineCode() { return lineCode; }
    public String getProcessType() { return processType; }
    public Integer getDailyCapacityPieces() { return dailyCapacityPieces; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
