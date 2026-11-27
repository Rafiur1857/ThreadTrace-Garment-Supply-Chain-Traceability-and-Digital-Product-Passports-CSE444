package com.threadtrace.passport.builder;

import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.AuditorSupplierConfidentialDetail;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.FootprintView;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.OriginStepView;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * GoF Design Pattern #4: Builder Pattern (Serves FR7, QA5).
 * Constructs immutable, versioned DigitalProductPassportSnapshot instances step-by-step
 * from heterogeneous subsystems (lineage, mass-balance claims, footprint, care rules,
 * and extensible QA5 custom field contributors).
 */
public class DigitalProductPassportBuilder {

    private String passportUid;
    private int versionNumber = 1;
    private UUID shipmentLotId;
    private String shipmentLotNumber;
    private String styleCode;
    private String brandTenantId;
    private String productDescription;
    private String fiberComposition;
    private BigDecimal verifiedOrganicPct = BigDecimal.ZERO;
    private BigDecimal verifiedRecycledPct = BigDecimal.ZERO;
    private final List<String> activeCertifications = new ArrayList<>();
    private final List<OriginStepView> originByProcessStep = new ArrayList<>();
    private String careAndRepairGuidance;
    private String endOfLifeGuidance;
    private FootprintView footprintPerPiece;
    private boolean hashChainVerified;
    private String qrCodeUrl;
    private final Map<String, Object> customPassportFields = new LinkedHashMap<>();
    private final List<AuditorSupplierConfidentialDetail> confidentialAuditorDetails = new ArrayList<>();
    private final List<String> complianceWarnings = new ArrayList<>();

    public DigitalProductPassportBuilder withIdentity(
            String passportUid,
            int versionNumber,
            UUID shipmentLotId,
            String shipmentLotNumber,
            String styleCode,
            String brandTenantId
    ) {
        this.passportUid = Objects.requireNonNull(passportUid);
        this.versionNumber = versionNumber;
        this.shipmentLotId = Objects.requireNonNull(shipmentLotId);
        this.shipmentLotNumber = Objects.requireNonNull(shipmentLotNumber);
        this.styleCode = Objects.requireNonNull(styleCode);
        this.brandTenantId = Objects.requireNonNull(brandTenantId);
        return this;
    }

    public DigitalProductPassportBuilder withMaterialComposition(
            String productDescription,
            String fiberComposition,
            BigDecimal verifiedOrganicPct,
            BigDecimal verifiedRecycledPct
    ) {
        this.productDescription = productDescription;
        this.fiberComposition = fiberComposition;
        this.verifiedOrganicPct = verifiedOrganicPct != null ? verifiedOrganicPct : BigDecimal.ZERO;
        this.verifiedRecycledPct = verifiedRecycledPct != null ? verifiedRecycledPct : BigDecimal.ZERO;
        return this;
    }

    public DigitalProductPassportBuilder withActiveCertifications(List<String> certCodes) {
        this.activeCertifications.clear();
        if (certCodes != null) {
            this.activeCertifications.addAll(certCodes);
        }
        return this;
    }

    public DigitalProductPassportBuilder addOriginStep(OriginStepView step) {
        this.originByProcessStep.add(step);
        return this;
    }

    public DigitalProductPassportBuilder withCircularityGuidance(
            String careAndRepairGuidance,
            String endOfLifeGuidance
    ) {
        this.careAndRepairGuidance = careAndRepairGuidance;
        this.endOfLifeGuidance = endOfLifeGuidance;
        return this;
    }

    public DigitalProductPassportBuilder withFootprintPerPiece(FootprintView footprint) {
        this.footprintPerPiece = footprint;
        return this;
    }

    public DigitalProductPassportBuilder withIntegrityAndQr(boolean hashChainVerified, String qrCodeUrl) {
        this.hashChainVerified = hashChainVerified;
        this.qrCodeUrl = qrCodeUrl;
        return this;
    }

    public DigitalProductPassportBuilder withCustomFields(Map<String, Object> extraFields) {
        if (extraFields != null) {
            this.customPassportFields.putAll(extraFields);
        }
        return this;
    }

    public DigitalProductPassportBuilder withAuditorConfidentialDetails(
            List<AuditorSupplierConfidentialDetail> details
    ) {
        this.confidentialAuditorDetails.clear();
        if (details != null) {
            this.confidentialAuditorDetails.addAll(details);
        }
        return this;
    }

    public DigitalProductPassportBuilder withComplianceWarnings(List<String> warnings) {
        this.complianceWarnings.clear();
        if (warnings != null) {
            this.complianceWarnings.addAll(warnings);
        }
        return this;
    }

    public DigitalProductPassportSnapshot build() {
        return new DigitalProductPassportSnapshot(
                passportUid,
                versionNumber,
                shipmentLotId,
                shipmentLotNumber,
                styleCode,
                brandTenantId,
                productDescription,
                fiberComposition,
                verifiedOrganicPct,
                verifiedRecycledPct,
                List.copyOf(activeCertifications),
                List.copyOf(originByProcessStep),
                careAndRepairGuidance,
                endOfLifeGuidance,
                footprintPerPiece,
                hashChainVerified,
                qrCodeUrl,
                Map.copyOf(customPassportFields),
                List.copyOf(confidentialAuditorDetails),
                List.copyOf(complianceWarnings),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }
}
