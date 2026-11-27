package com.threadtrace.footprint.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class MassBasedAllocationStrategy implements FootprintAllocationStrategy {

    @Override
    public String getStrategyName() {
        return "BY_MASS";
    }

    @Override
    public BigDecimal computeAllocationRatio(
            BigDecimal contributedMassKg,
            BigDecimal parentTotalMassKg,
            int contributedPieces,
            int parentTotalPieces
    ) {
        if (parentTotalMassKg == null || parentTotalMassKg.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ONE;
        }
        BigDecimal ratio = contributedMassKg.divide(parentTotalMassKg, 6, RoundingMode.HALF_UP);
        return ratio.min(BigDecimal.ONE);
    }
}
