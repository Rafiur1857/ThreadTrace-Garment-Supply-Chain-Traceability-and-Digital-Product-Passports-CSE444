package com.threadtrace.lineage.composite;

import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.visitor.LineageVisitor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * GoF Design Pattern #1: Composite Pattern — Component Interface (Serves FR2, FR3, QA1).
 * Treats raw material leaf lots and multi-parent split/merged production lots uniformly.
 */
public interface LineageNode {

    UUID getLotId();

    String getLotNumber();

    String getStyleCode();

    String getBrandTenantId();

    UUID getFacilityId();

    String getProcessStep();

    LotStatus getLifecycleStatus();

    BigDecimal getEquivalentMassKg();

    int getPieceCount();

    BigDecimal getWaterLiters();

    BigDecimal getEnergyKwh();

    BigDecimal getClaimedOrganicPct();

    BigDecimal getClaimedRecycledPct();

    boolean isComplianceFlagged();

    String getComplianceFlagReason();

    List<LineageContributionEdge> getUpstreamContributions();

    <T> T accept(LineageVisitor<T> visitor);
}
