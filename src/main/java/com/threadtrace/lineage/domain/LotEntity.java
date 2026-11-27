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

@Entity
@Table(name = "lots")
public class LotEntity {

    @Id
    private UUID id;

    @Column(name = "lot_number", nullable = false, unique = true, length = 80)
    private String lotNumber;

    @Column(name = "style_code", nullable = false, length = 64)
    private String styleCode;

    @Column(name = "brand_tenant_id", nullable = false, length = 64)
    private String brandTenantId;

    @Column(name = "facility_id", nullable = false)
    private UUID facilityId;

    @Column(name = "material_description", nullable = false, length = 255)
    private String materialDescription;

    @Column(name = "fiber_composition", nullable = false, length = 255)
    private String fiberComposition;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false, length = 32)
    private LotStatus lifecycleStatus;

    @Column(name = "current_quantity", nullable = false, precision = 14, scale = 4)
    private BigDecimal currentQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_of_measure", nullable = false, length = 20)
    private UnitOfMeasure unitOfMeasure;

    @Column(name = "equivalent_mass_kg", nullable = false, precision = 14, scale = 4)
    private BigDecimal equivalentMassKg;

    @Column(name = "piece_count", nullable = false)
    private Integer pieceCount;

    @Column(name = "claimed_organic_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal claimedOrganicPct;

    @Column(name = "claimed_recycled_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal claimedRecycledPct;

    @Column(name = "verified_organic_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal verifiedOrganicPct;

    @Column(name = "verified_recycled_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal verifiedRecycledPct;

    @Column(name = "compliance_flagged", nullable = false)
    private boolean complianceFlagged;

    @Column(name = "compliance_flag_reason", length = 500)
    private String complianceFlagReason;

    @Column(name = "latest_event_hash", nullable = false, length = 64)
    private String latestEventHash;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected LotEntity() {
    }

    public LotEntity(
            UUID id,
            String lotNumber,
            String styleCode,
            String brandTenantId,
            UUID facilityId,
            String materialDescription,
            String fiberComposition,
            LotStatus lifecycleStatus,
            BigDecimal currentQuantity,
            UnitOfMeasure unitOfMeasure,
            BigDecimal equivalentMassKg,
            Integer pieceCount,
            BigDecimal claimedOrganicPct,
            BigDecimal claimedRecycledPct,
            BigDecimal verifiedOrganicPct,
            BigDecimal verifiedRecycledPct,
            boolean complianceFlagged,
            String complianceFlagReason,
            String latestEventHash
    ) {
        this.id = id;
        this.lotNumber = lotNumber;
        this.styleCode = styleCode;
        this.brandTenantId = brandTenantId;
        this.facilityId = facilityId;
        this.materialDescription = materialDescription;
        this.fiberComposition = fiberComposition;
        this.lifecycleStatus = lifecycleStatus;
        this.currentQuantity = currentQuantity;
        this.unitOfMeasure = unitOfMeasure;
        this.equivalentMassKg = equivalentMassKg;
        this.pieceCount = pieceCount;
        this.claimedOrganicPct = claimedOrganicPct;
        this.claimedRecycledPct = claimedRecycledPct;
        this.verifiedOrganicPct = verifiedOrganicPct;
        this.verifiedRecycledPct = verifiedRecycledPct;
        this.complianceFlagged = complianceFlagged;
        this.complianceFlagReason = complianceFlagReason;
        this.latestEventHash = latestEventHash;
        this.createdAt = OffsetDateTime.now();
    }

    public void applyEventUpdate(
            LotStatus nextStatus,
            BigDecimal updatedQty,
            UnitOfMeasure unit,
            BigDecimal updatedMassKg,
            Integer updatedPieces,
            BigDecimal verifiedOrganic,
            BigDecimal verifiedRecycled,
            boolean flagged,
            String flagReason,
            String newEventHash
    ) {
        this.lifecycleStatus = nextStatus;
        this.currentQuantity = updatedQty;
        this.unitOfMeasure = unit;
        this.equivalentMassKg = updatedMassKg;
        this.pieceCount = updatedPieces;
        this.verifiedOrganicPct = verifiedOrganic;
        this.verifiedRecycledPct = verifiedRecycled;
        this.complianceFlagged = flagged;
        this.complianceFlagReason = flagReason;
        this.latestEventHash = newEventHash;
    }

    public UUID getId() { return id; }
    public String getLotNumber() { return lotNumber; }
    public String getStyleCode() { return styleCode; }
    public String getBrandTenantId() { return brandTenantId; }
    public UUID getFacilityId() { return facilityId; }
    public String getMaterialDescription() { return materialDescription; }
    public String getFiberComposition() { return fiberComposition; }
    public LotStatus getLifecycleStatus() { return lifecycleStatus; }
    public BigDecimal getCurrentQuantity() { return currentQuantity; }
    public UnitOfMeasure getUnitOfMeasure() { return unitOfMeasure; }
    public BigDecimal getEquivalentMassKg() { return equivalentMassKg; }
    public Integer getPieceCount() { return pieceCount; }
    public BigDecimal getClaimedOrganicPct() { return claimedOrganicPct; }
    public BigDecimal getClaimedRecycledPct() { return claimedRecycledPct; }
    public BigDecimal getVerifiedOrganicPct() { return verifiedOrganicPct; }
    public BigDecimal getVerifiedRecycledPct() { return verifiedRecycledPct; }
    public boolean isComplianceFlagged() { return complianceFlagged; }
    public String getComplianceFlagReason() { return complianceFlagReason; }
    public String getLatestEventHash() { return latestEventHash; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
