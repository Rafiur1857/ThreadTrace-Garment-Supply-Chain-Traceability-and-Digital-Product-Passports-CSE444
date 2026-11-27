package com.threadtrace.passport.builder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable Digital Product Passport (DPP) Product constructed by DigitalProductPassportBuilder.
 */
public record DigitalProductPassportSnapshot(
        String passportUid,
        int versionNumber,
        UUID shipmentLotId,
        String shipmentLotNumber,
        String styleCode,
        String brandTenantId,
        String productDescription,
        String fiberComposition,
        BigDecimal verifiedOrganicPct,
        BigDecimal verifiedRecycledPct,
        List<String> activeCertifications,
        List<OriginStepView> originByProcessStep,
        String careAndRepairGuidance,
        String endOfLifeGuidance,
        FootprintView footprintPerPiece,
        boolean hashChainVerified,
        String qrCodeUrl,
        Map<String, Object> customPassportFields,
        List<AuditorSupplierConfidentialDetail> confidentialAuditorDetails,
        List<String> complianceWarnings,
        OffsetDateTime generatedAt
) {
    public record OriginStepView(
            String processStep,
            String facilityName,
            String countryCode,
            String publicCityOrRegion
    ) {}

    public record FootprintView(
            String allocationMethod,
            BigDecimal waterLitersPerPiece,
            BigDecimal energyKwhPerPiece,
            BigDecimal co2eKgPerPiece
    ) {}

    public record AuditorSupplierConfidentialDetail(
            String partyCode,
            String partyName,
            String facilityCode,
            BigDecimal unitPriceUsd,
            String exactAddress,
            Integer workerCount
    ) {}
}
