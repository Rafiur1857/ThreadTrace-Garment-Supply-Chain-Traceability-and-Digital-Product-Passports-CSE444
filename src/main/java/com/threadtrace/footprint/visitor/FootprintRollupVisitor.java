package com.threadtrace.footprint.visitor;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.footprint.strategy.FootprintAllocationStrategy;
import com.threadtrace.lineage.composite.CompositeTransformedLotNode;
import com.threadtrace.lineage.composite.LeafSourceLotNode;
import com.threadtrace.lineage.composite.LineageContributionEdge;
import com.threadtrace.lineage.visitor.LineageVisitor;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * GoF Design Pattern #2: Visitor Pattern — Concrete Visitor for FR6 (Footprint Roll-Up).
 * Traverses the Composite lineage tree and computes cumulative water, energy, and CO2e
 * using the configured FootprintAllocationStrategy (Strategy Pattern).
 */
public class FootprintRollupVisitor implements LineageVisitor<FootprintSummary> {

    private final FootprintAllocationStrategy allocationStrategy;
    private final ThreadTraceProperties properties;

    public FootprintRollupVisitor(
            FootprintAllocationStrategy allocationStrategy,
            ThreadTraceProperties properties
    ) {
        this.allocationStrategy = allocationStrategy;
        this.properties = properties;
    }

    @Override
    public FootprintSummary visitLeaf(LeafSourceLotNode leaf) {
        BigDecimal directCo2e = computeStepCo2e(
                leaf.getProcessStep(),
                leaf.getEquivalentMassKg(),
                leaf.getWaterLiters(),
                leaf.getEnergyKwh()
        );
        return buildSummary(leaf.getWaterLiters(), leaf.getEnergyKwh(), directCo2e, leaf.getPieceCount());
    }

    @Override
    public FootprintSummary visitComposite(CompositeTransformedLotNode composite) {
        BigDecimal cumulativeWater = composite.getWaterLiters();
        BigDecimal cumulativeEnergy = composite.getEnergyKwh();
        BigDecimal cumulativeCo2e = computeStepCo2e(
                composite.getProcessStep(),
                composite.getEquivalentMassKg(),
                composite.getWaterLiters(),
                composite.getEnergyKwh()
        );

        for (LineageContributionEdge edge : composite.getUpstreamContributions()) {
            FootprintSummary parentFootprint = edge.parentNode().accept(this);
            BigDecimal ratio = allocationStrategy.computeAllocationRatio(
                    edge.contributedMassKg(),
                    edge.parentNode().getEquivalentMassKg(),
                    edge.contributedPieces(),
                    edge.parentNode().getPieceCount()
            );
            cumulativeWater = cumulativeWater.add(parentFootprint.totalWaterLiters().multiply(ratio));
            cumulativeEnergy = cumulativeEnergy.add(parentFootprint.totalEnergyKwh().multiply(ratio));
            cumulativeCo2e = cumulativeCo2e.add(parentFootprint.totalCo2eKg().multiply(ratio));
        }

        return buildSummary(cumulativeWater, cumulativeEnergy, cumulativeCo2e, composite.getPieceCount());
    }

    private BigDecimal computeStepCo2e(
            String processStep,
            BigDecimal massKg,
            BigDecimal waterLiters,
            BigDecimal energyKwh
    ) {
        BigDecimal baseFactor = properties.footprint().getBaseCo2ePerKg(processStep);
        BigDecimal processBaseCo2e = massKg.multiply(baseFactor);
        BigDecimal energyCo2e = energyKwh.multiply(properties.footprint().co2eKgPerKwh());
        BigDecimal waterCo2e = waterLiters.multiply(properties.footprint().co2eKgPerLiterWater());
        return processBaseCo2e.add(energyCo2e).add(waterCo2e).setScale(4, RoundingMode.HALF_UP);
    }

    private FootprintSummary buildSummary(
            BigDecimal totalWater,
            BigDecimal totalEnergy,
            BigDecimal totalCo2e,
            int pieceCount
    ) {
        int divisor = Math.max(pieceCount, 1);
        BigDecimal bdPieces = BigDecimal.valueOf(divisor);
        return new FootprintSummary(
                allocationStrategy.getStrategyName(),
                totalWater.setScale(4, RoundingMode.HALF_UP),
                totalEnergy.setScale(4, RoundingMode.HALF_UP),
                totalCo2e.setScale(4, RoundingMode.HALF_UP),
                totalWater.divide(bdPieces, 4, RoundingMode.HALF_UP),
                totalEnergy.divide(bdPieces, 4, RoundingMode.HALF_UP),
                totalCo2e.divide(bdPieces, 4, RoundingMode.HALF_UP)
        );
    }
}
