package com.threadtrace.lineage.composite;

import java.math.BigDecimal;

public record LineageContributionEdge(
        LineageNode parentNode,
        String processStep,
        BigDecimal contributedMassKg,
        int contributedPieces
) {
}
