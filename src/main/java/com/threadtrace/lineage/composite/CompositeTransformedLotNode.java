package com.threadtrace.lineage.composite;

import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.visitor.LineageVisitor;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * GoF Design Pattern #1: Composite Pattern — Composite Node.
 * Represents a lot produced by splitting or merging one or more upstream lots.
 */
public class CompositeTransformedLotNode implements LineageNode {

    private final UUID lotId;
    private final String lotNumber;
    private final String styleCode;
    private final String brandTenantId;
    private final UUID facilityId;
    private final String processStep;
    private final LotStatus lifecycleStatus;
    private final BigDecimal equivalentMassKg;
    private final int pieceCount;
    private final BigDecimal waterLiters;
    private final BigDecimal energyKwh;
    private final BigDecimal claimedOrganicPct;
    private final BigDecimal claimedRecycledPct;
    private final boolean complianceFlagged;
    private final String complianceFlagReason;
    private final List<LineageContributionEdge> upstreamContributions;

    public CompositeTransformedLotNode(
            UUID lotId,
            String lotNumber,
            String styleCode,
            String brandTenantId,
            UUID facilityId,
            String processStep,
            LotStatus lifecycleStatus,
            BigDecimal equivalentMassKg,
            int pieceCount,
            BigDecimal waterLiters,
            BigDecimal energyKwh,
            BigDecimal claimedOrganicPct,
            BigDecimal claimedRecycledPct,
            boolean complianceFlagged,
            String complianceFlagReason,
            List<LineageContributionEdge> upstreamContributions
    ) {
        this.lotId = lotId;
        this.lotNumber = lotNumber;
        this.styleCode = styleCode;
        this.brandTenantId = brandTenantId;
        this.facilityId = facilityId;
        this.processStep = processStep;
        this.lifecycleStatus = lifecycleStatus;
        this.equivalentMassKg = equivalentMassKg;
        this.pieceCount = pieceCount;
        this.waterLiters = waterLiters;
        this.energyKwh = energyKwh;
        this.claimedOrganicPct = claimedOrganicPct;
        this.claimedRecycledPct = claimedRecycledPct;
        this.complianceFlagged = complianceFlagged;
        this.complianceFlagReason = complianceFlagReason;
        this.upstreamContributions = List.copyOf(upstreamContributions);
    }

    @Override public UUID getLotId() { return lotId; }
    @Override public String getLotNumber() { return lotNumber; }
    @Override public String getStyleCode() { return styleCode; }
    @Override public String getBrandTenantId() { return brandTenantId; }
    @Override public UUID getFacilityId() { return facilityId; }
    @Override public String getProcessStep() { return processStep; }
    @Override public LotStatus getLifecycleStatus() { return lifecycleStatus; }
    @Override public BigDecimal getEquivalentMassKg() { return equivalentMassKg; }
    @Override public int getPieceCount() { return pieceCount; }
    @Override public BigDecimal getWaterLiters() { return waterLiters; }
    @Override public BigDecimal getEnergyKwh() { return energyKwh; }
    @Override public BigDecimal getClaimedOrganicPct() { return claimedOrganicPct; }
    @Override public BigDecimal getClaimedRecycledPct() { return claimedRecycledPct; }
    @Override public boolean isComplianceFlagged() { return complianceFlagged; }
    @Override public String getComplianceFlagReason() { return complianceFlagReason; }

    @Override
    public List<LineageContributionEdge> getUpstreamContributions() {
        return Collections.unmodifiableList(upstreamContributions);
    }

    @Override
    public <T> T accept(LineageVisitor<T> visitor) {
        return visitor.visitComposite(this);
    }
}
