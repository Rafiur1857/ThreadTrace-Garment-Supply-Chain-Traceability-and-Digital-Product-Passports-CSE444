package com.threadtrace.bulkimport.adapter;

import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.UnitOfMeasure;

import java.math.BigDecimal;
import java.util.UUID;

public record CanonicalLotImportRow(
        int rowNumber,
        String lotNumber,
        String styleCode,
        String brandTenantId,
        UUID facilityId,
        LotEventType eventType,
        String processStep,
        String materialDescription,
        String fiberComposition,
        BigDecimal inputMassKg,
        BigDecimal outputMassKg,
        UnitOfMeasure unitOfMeasure,
        int outputPieces,
        BigDecimal claimedOrganicPct,
        BigDecimal claimedRecycledPct,
        BigDecimal waterLiters,
        BigDecimal energyKwh
) {
}
