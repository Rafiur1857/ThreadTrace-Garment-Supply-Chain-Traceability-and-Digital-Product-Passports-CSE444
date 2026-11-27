package com.threadtrace.passport.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.evidence.api.EvidenceService;
import com.threadtrace.footprint.strategy.AllocationStrategyRegistry;
import com.threadtrace.footprint.strategy.FootprintAllocationStrategy;
import com.threadtrace.footprint.visitor.FootprintRollupVisitor;
import com.threadtrace.footprint.visitor.FootprintSummary;
import com.threadtrace.integrity.api.HashChainService;
import com.threadtrace.lineage.composite.LineageContributionEdge;
import com.threadtrace.lineage.composite.LineageNode;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.repository.LotRepository;
import com.threadtrace.lineage.trace.RecursiveLineageQueryDao;
import com.threadtrace.massbalance.visitor.CertifiedClaimRollupVisitor;
import com.threadtrace.massbalance.visitor.CertifiedClaimSummary;
import com.threadtrace.party.domain.FacilityEntity;
import com.threadtrace.party.domain.PartyEntity;
import com.threadtrace.party.repository.FacilityRepository;
import com.threadtrace.party.repository.PartyRepository;
import com.threadtrace.passport.builder.DigitalProductPassportBuilder;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.AuditorSupplierConfidentialDetail;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.FootprintView;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.OriginStepView;
import com.threadtrace.passport.builder.PassportCustomFieldContributor;
import com.threadtrace.passport.cache.ResilientPassportCacheService;
import com.threadtrace.passport.cache.ResilientPassportCacheService.CachedPublicPassport;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.repository.PassportVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PassportPublicationService {

    private final LotRepository lotRepository;
    private final FacilityRepository facilityRepository;
    private final PartyRepository partyRepository;
    private final RecursiveLineageQueryDao lineageQueryDao;
    private final AllocationStrategyRegistry strategyRegistry;
    private final EvidenceService evidenceService;
    private final HashChainService hashChainService;
    private final PassportVersionRepository passportVersionRepository;
    private final ResilientPassportCacheService passportCacheService;
    private final List<PassportCustomFieldContributor> customContributors;
    private final ThreadTraceProperties properties;
    private final ObjectMapper objectMapper;

    public PassportPublicationService(
            LotRepository lotRepository,
            FacilityRepository facilityRepository,
            PartyRepository partyRepository,
            RecursiveLineageQueryDao lineageQueryDao,
            AllocationStrategyRegistry strategyRegistry,
            EvidenceService evidenceService,
            HashChainService hashChainService,
            PassportVersionRepository passportVersionRepository,
            ResilientPassportCacheService passportCacheService,
            List<PassportCustomFieldContributor> customContributors,
            ThreadTraceProperties properties,
            ObjectMapper objectMapper
    ) {
        this.lotRepository = lotRepository;
        this.facilityRepository = facilityRepository;
        this.partyRepository = partyRepository;
        this.lineageQueryDao = lineageQueryDao;
        this.strategyRegistry = strategyRegistry;
        this.evidenceService = evidenceService;
        this.hashChainService = hashChainService;
        this.passportVersionRepository = passportVersionRepository;
        this.passportCacheService = passportCacheService;
        this.customContributors = customContributors != null ? customContributors : Collections.emptyList();
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PassportVersionEntity publishOrUpdatePassport(
            UUID shipmentLotId,
            String requestedAllocationStrategy,
            Map<String, Object> dynamicExtraFields,
            String publishReason
    ) {
        LotEntity shipmentLot = lotRepository.findById(shipmentLotId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment lot not found: " + shipmentLotId));

        String passportUid = "DPP-" + shipmentLot.getStyleCode() + "-" + shipmentLot.getLotNumber();

        List<PassportVersionEntity> existingVersions =
                passportVersionRepository.findByPassportUidOrderByVersionNumberDesc(passportUid);
        int nextVersion = existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersionNumber() + 1;
        for (PassportVersionEntity old : existingVersions) {
            if (old.isCurrent()) {
                old.markSuperseded();
                passportVersionRepository.save(old);
            }
        }
        if (!existingVersions.isEmpty()) {
            passportVersionRepository.flush();
        }

        // 1. Build Composite Lineage Tree
        LineageNode rootNode = lineageQueryDao.buildCompositeLineageTree(shipmentLotId);

        // 2. Execute Visitor #1: FootprintRollupVisitor with Strategy Pattern
        FootprintAllocationStrategy strategy = strategyRegistry.getStrategy(requestedAllocationStrategy);
        FootprintSummary footprint = rootNode.accept(new FootprintRollupVisitor(strategy, properties));

        // 3. Execute Visitor #2: CertifiedClaimRollupVisitor (QA2 & FR4/FR5)
        CertifiedClaimSummary claimSummary = rootNode.accept(
                new CertifiedClaimRollupVisitor(evidenceService::inspectEvidenceForLot));

        // 4. Verify cryptographic SHA-256 hash chain (FR10)
        boolean chainIntact = hashChainService.verifyLotChain(shipmentLotId).chainIntact();

        // 5. Collect step-by-step origins and confidential auditor details
        List<OriginStepView> publicSteps = new ArrayList<>();
        List<AuditorSupplierConfidentialDetail> confidentialDetails = new ArrayList<>();
        Set<UUID> visitedFacilities = new LinkedHashSet<>();
        collectLineageFacilities(rootNode, publicSteps, confidentialDetails, visitedFacilities);

        // 6. Collect extensible custom fields (QA5)
        Map<String, Object> mergedCustomFields = new LinkedHashMap<>();
        for (PassportCustomFieldContributor contributor : customContributors) {
            mergedCustomFields.putAll(contributor.contributeFields(rootNode));
        }
        if (dynamicExtraFields != null) {
            mergedCustomFields.putAll(dynamicExtraFields);
        }

        String qrUrl = resolveQrCodeUrl(passportUid);

        // 7. Build Auditor (full), Brand (tenant-scoped, no competitor pricing), and Public (strictly redacted) snapshots
        DigitalProductPassportBuilder baseBuilder = new DigitalProductPassportBuilder()
                .withIdentity(
                        passportUid,
                        nextVersion,
                        shipmentLot.getId(),
                        shipmentLot.getLotNumber(),
                        shipmentLot.getStyleCode(),
                        shipmentLot.getBrandTenantId()
                )
                .withMaterialComposition(
                        shipmentLot.getMaterialDescription(),
                        shipmentLot.getFiberComposition(),
                        claimSummary.verifiedOrganicPct(),
                        claimSummary.verifiedRecycledPct()
                )
                .withActiveCertifications(claimSummary.activeCertificateCodes())
                .withCircularityGuidance(
                        properties.passport().defaultCareInstructions(),
                        properties.passport().defaultEndOfLifeGuidance()
                )
                .withFootprintPerPiece(new FootprintView(
                        footprint.allocationStrategyUsed(),
                        footprint.waterLitersPerPiece(),
                        footprint.energyKwhPerPiece(),
                        footprint.co2eKgPerPiece()
                ))
                .withIntegrityAndQr(chainIntact, qrUrl)
                .withCustomFields(mergedCustomFields);

        for (OriginStepView step : publicSteps) {
            baseBuilder.addOriginStep(step);
        }

        // PUBLIC snapshot: ZERO confidential fields, ZERO internal compliance warning strings
        DigitalProductPassportSnapshot publicSnapshot = baseBuilder
                .withAuditorConfidentialDetails(Collections.emptyList())
                .withComplianceWarnings(Collections.emptyList())
                .build();

        // BRAND snapshot: includes compliance warnings for their own lots, but NO raw unitPrice/exactAddress/workerCount in public fields
        DigitalProductPassportSnapshot brandSnapshot = baseBuilder
                .withAuditorConfidentialDetails(Collections.emptyList())
                .withComplianceWarnings(claimSummary.detectedAnomalies())
                .build();

        // AUDITOR snapshot: includes full unredacted supplier prices, exact street addresses, worker counts, and anomalies
        DigitalProductPassportSnapshot auditorSnapshot = baseBuilder
                .withAuditorConfidentialDetails(confidentialDetails)
                .withComplianceWarnings(claimSummary.detectedAnomalies())
                .build();

        try {
            String publicJson = objectMapper.writeValueAsString(publicSnapshot);
            String brandJson = objectMapper.writeValueAsString(brandSnapshot);
            String auditorJson = objectMapper.writeValueAsString(auditorSnapshot);
            String etag = "\"" + HashChainService.sha256Hex(publicJson).substring(0, 32) + "\"";

            PassportVersionEntity entity = new PassportVersionEntity(
                    UUID.randomUUID(),
                    passportUid,
                    shipmentLot.getId(),
                    shipmentLot.getStyleCode(),
                    shipmentLot.getBrandTenantId(),
                    nextVersion,
                    true,
                    publicJson,
                    brandJson,
                    auditorJson,
                    etag,
                    publishReason
            );
            passportVersionRepository.save(entity);

            // Warm Resilient Cache (QA4)
            passportCacheService.putPublicPassport(
                    passportUid,
                    new CachedPublicPassport(publicJson, etag, nextVersion)
            );
            return entity;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize Digital Product Passport snapshots", e);
        }
    }

    private String resolveQrCodeUrl(String passportUid) {
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/passports/{uid}/qr.png")
                    .buildAndExpand(passportUid)
                    .toUriString();
        } catch (IllegalStateException ex) {
            String base = properties.passport().publicBaseUrl();
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            return base + "/passports/" + passportUid + "/qr.png";
        }
    }

    private void collectLineageFacilities(
            LineageNode node,
            List<OriginStepView> publicSteps,
            List<AuditorSupplierConfidentialDetail> confidentialDetails,
            Set<UUID> visitedFacilities
    ) {
        for (LineageContributionEdge edge : node.getUpstreamContributions()) {
            collectLineageFacilities(edge.parentNode(), publicSteps, confidentialDetails, visitedFacilities);
        }
        FacilityEntity facility = facilityRepository.findById(node.getFacilityId()).orElse(null);
        if (facility != null && visitedFacilities.add(facility.getId())) {
            publicSteps.add(new OriginStepView(
                    node.getProcessStep(),
                    facility.getFacilityName(),
                    facility.getCountryCode(),
                    facility.getPublicCity()
            ));
            PartyEntity party = partyRepository.findById(facility.getPartyId()).orElse(null);
            confidentialDetails.add(new AuditorSupplierConfidentialDetail(
                    party != null ? party.getPartyCode() : "UNKNOWN",
                    party != null ? party.getName() : facility.getFacilityName(),
                    facility.getFacilityCode(),
                    party != null ? party.getUnitPriceUsd() : null,
                    facility.getExactAddress(),
                    facility.getWorkerCount()
            ));
        }
    }
}
