package com.threadtrace.footprint.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class PieceCountAllocationStrategy implements FootprintAllocationStrategy {

    @Override
    public String getStrategyName() {
        return "BY_PIECE_COUNT";
    }

    @Override
    public BigDecimal computeAllocationRatio(
            BigDecimal contributedMassKg,
            BigDecimal parentTotalMassKg,
            int contributedPieces,
            int parentTotalPieces
    ) {
        if (parentTotalPieces <= 0 || contributedPieces <= 0) {
            if (parentTotalMassKg != null && parentTotalMassKg.compareTo(BigDecimal.ZERO) > 0) {
                return contributedMassKg.divide(parentTotalMassKg, 6, RoundingMode.HALF_UP).min(BigDecimal.ONE);
            }
            return BigDecimal.ONE;
        }
        return BigDecimal.valueOf(contributedPieces)
                .divide(BigDecimal.valueOf(parentTotalPieces), 6, RoundingMode.HALF_UP)
                .min(BigDecimal.ONE);
    }
}
