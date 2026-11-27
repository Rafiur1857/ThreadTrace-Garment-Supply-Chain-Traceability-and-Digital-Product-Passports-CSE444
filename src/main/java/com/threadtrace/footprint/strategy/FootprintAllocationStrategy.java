package com.threadtrace.footprint.strategy;

import java.math.BigDecimal;

/**
 * GoF Design Pattern #3: Strategy Pattern (Serves FR6, QA5).
 * Encapsulates how upstream water, energy, and CO2e are allocated across
 * split and merged lots (either by mass or by piece count).
 */
public interface FootprintAllocationStrategy {

    String getStrategyName();

    BigDecimal computeAllocationRatio(
            BigDecimal contributedMassKg,
            BigDecimal parentTotalMassKg,
            int contributedPieces,
            int parentTotalPieces
    );
}
