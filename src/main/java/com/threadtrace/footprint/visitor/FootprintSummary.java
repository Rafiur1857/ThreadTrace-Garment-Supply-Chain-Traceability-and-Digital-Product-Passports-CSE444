package com.threadtrace.footprint.visitor;

import java.math.BigDecimal;

public record FootprintSummary(
        String allocationStrategyUsed,
        BigDecimal totalWaterLiters,
        BigDecimal totalEnergyKwh,
        BigDecimal totalCo2eKg,
        BigDecimal waterLitersPerPiece,
        BigDecimal energyKwhPerPiece,
        BigDecimal co2eKgPerPiece
) {
}
