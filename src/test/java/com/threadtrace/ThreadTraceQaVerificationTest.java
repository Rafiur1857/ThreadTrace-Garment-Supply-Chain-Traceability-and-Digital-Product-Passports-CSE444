package com.threadtrace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.audience.proxy.AudienceProtectionPassportProxy;
import com.threadtrace.audience.proxy.DefaultPassportViewService;
import com.threadtrace.audience.proxy.PassportViewService.PassportEnvelope;
import com.threadtrace.bulkimport.adapter.CanonicalLotImportRow;
import com.threadtrace.bulkimport.adapter.CsvCuttingReportAdapter;
import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.config.ThreadTraceProperties.EvidenceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.FootprintConfig;
import com.threadtrace.common.config.ThreadTraceProperties.MassBalanceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.PassportConfig;
import com.threadtrace.common.config.ThreadTraceProperties.ProcessStepFactor;
import com.threadtrace.common.config.ThreadTraceProperties.ViolationPolicy;
import com.threadtrace.common.error.ConfidentialAccessException;
import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.footprint.strategy.FootprintAllocationStrategy;
import com.threadtrace.footprint.strategy.MassBasedAllocationStrategy;
import com.threadtrace.footprint.strategy.PieceCountAllocationStrategy;
import com.threadtrace.footprint.visitor.FootprintRollupVisitor;
import com.threadtrace.footprint.visitor.FootprintSummary;
import com.threadtrace.integrity.api.HashChainService;
import com.threadtrace.lineage.composite.CompositeTransformedLotNode;
import com.threadtrace.lineage.composite.LeafSourceLotNode;
import com.threadtrace.lineage.composite.LineageContributionEdge;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.state.InProductionState;
import com.threadtrace.lineage.state.PackedState;
import com.threadtrace.lineage.state.QuarantinedState;
import com.threadtrace.lineage.state.ReceivedState;
import com.threadtrace.lineage.state.ShippedState;
import com.threadtrace.massbalance.visitor.CertifiedClaimRollupVisitor;
import com.threadtrace.massbalance.visitor.CertifiedClaimRollupVisitor.LotEvidenceSnapshot;
import com.threadtrace.massbalance.visitor.CertifiedClaimSummary;
import com.threadtrace.passport.builder.DigitalProductPassportBuilder;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot.AuditorSupplierConfidentialDetail;
import com.threadtrace.passport.cache.ResilientPassportCacheService;
import com.threadtrace.passport.cache.ResilientPassportCacheService.CachedPublicPassport;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.repository.PassportVersionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Requirement C5 & QA2-QA5: Verifies all 8 GoF Design Patterns, QA2 planted compliance
 * problems, QA3 confidentiality & cross-brand refusal, QA4 DB-down cache resilience,
 * QA5 configuration adaptability, and FR10 SHA-256 hash chain tamper detection.
 */
class ThreadTraceQaVerificationTest {

    private ThreadTraceProperties properties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        properties = new ThreadTraceProperties(
                new MassBalanceConfig(ViolationPolicy.FLAG_QUARANTINE, Map.of(
                        "CUT", new BigDecimal("0.12"),
                        "SEW", new BigDecimal("0.03")
                )),
                new FootprintConfig(
                        "BY_MASS",
                        new BigDecimal("0.62"),
                        new BigDecimal("0.0015"),
                        Map.of(
                                "RECEIVE", new ProcessStepFactor(new BigDecimal("0.05")),
                                "CUT", new ProcessStepFactor(new BigDecimal("0.18")),
                                "SEW", new ProcessStepFactor(new BigDecimal("0.42"))
                        )
                ),
                new EvidenceConfig("LOCAL_DISK", "./target/test-evidence", 30,
                        List.of("GOTS_ORGANIC", "GRS_RECYCLED")),
                new PassportConfig("http://localhost:8080", 3600, "Wash cold", "Recycle")
        );
        objectMapper = new ObjectMapper().findAndRegisterModules();
    }

    @Test
    @DisplayName("QA2: Detects all 4 planted problems (over-claimed recycled, expired cert, excess cutting loss, orphan lot)")
    void qa2DetectsAllFourPlantedProblems() {
        UUID orphanLotId = UUID.randomUUID();
        UUID expiredCertLotId = UUID.randomUUID();
        UUID validRecycledLotId = UUID.randomUUID();
        UUID mergedOverclaimLotId = UUID.randomUUID();

        // 1. Orphan lot (hasReceiveEvent = false)
        LeafSourceLotNode orphanLeaf = new LeafSourceLotNode(
                orphanLotId, "LOT-ORPHAN-501", "ST-500", "NORDIC-BRAND", UUID.randomUUID(),
                "CUT", LotStatus.IN_PRODUCTION, new BigDecimal("50.0"), 200,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.0"), BigDecimal.ZERO,
                false, false, null
        );

        // 2. Expired certificate lot
        LeafSourceLotNode expiredCertLeaf = new LeafSourceLotNode(
                expiredCertLotId, "LOT-EXPCERT-301", "ST-300", "NORDIC-BRAND", UUID.randomUUID(),
                "RECEIVE", LotStatus.RECEIVED, new BigDecimal("100.0"), 400,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.0"), BigDecimal.ZERO,
                true, false, null
        );

        // 3. Valid 30% recycled input merged into a child lot over-claiming 80% recycled + 18% cutting loss flag
        LeafSourceLotNode recycledInputLeaf = new LeafSourceLotNode(
                validRecycledLotId, "LOT-GRS-201", "ST-200", "NORDIC-BRAND", UUID.randomUUID(),
                "RECEIVE", LotStatus.RECEIVED, new BigDecimal("100.0"), 400,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00"),
                true, false, null
        );

        CompositeTransformedLotNode overclaimedComposite = new CompositeTransformedLotNode(
                mergedOverclaimLotId, "LOT-OVERCLAIM-202", "ST-200", "NORDIC-BRAND", UUID.randomUUID(),
                "CUT", LotStatus.QUARANTINED, new BigDecimal("82.0"), 320,
                BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, new BigDecimal("80.00"),
                true, "Process loss violation at CUT: actual loss 18.00% exceeds allowed maximum 12.00%.",
                List.of(
                        new LineageContributionEdge(recycledInputLeaf, "CUT", new BigDecimal("100.0"), 400),
                        new LineageContributionEdge(expiredCertLeaf, "CUT", new BigDecimal("50.0"), 200),
                        new LineageContributionEdge(orphanLeaf, "CUT", new BigDecimal("20.0"), 80)
                )
        );

        CertifiedClaimRollupVisitor visitor = new CertifiedClaimRollupVisitor(lotId -> {
            if (lotId.equals(expiredCertLotId)) {
                return new LotEvidenceSnapshot(false, false, true, List.of(), List.of("CERT-EXP-900"));
            }
            if (lotId.equals(validRecycledLotId)) {
                return new LotEvidenceSnapshot(false, true, false, List.of("CERT-GRS-2027-OK"), List.of());
            }
            return new LotEvidenceSnapshot(false, false, false, List.of(), List.of());
        });

        CertifiedClaimSummary summary = overclaimedComposite.accept(visitor);

        assertFalse(summary.allClaimsSupported());
        assertTrue(summary.detectedAnomalies().stream().anyMatch(a -> a.contains("ORPHAN_LOT_DETECTED")));
        assertTrue(summary.detectedAnomalies().stream().anyMatch(a -> a.contains("EXPIRED_CERTIFICATE")));
        assertTrue(summary.detectedAnomalies().stream().anyMatch(a -> a.contains("actual loss 18.00% exceeds allowed maximum 12.00%")));
        assertTrue(summary.detectedAnomalies().stream().anyMatch(a -> a.contains("OVER_CLAIMED_RECYCLED")));
        // Verified recycled percentage is strictly capped at certified lineage input (100*30 / 170 = 17.65%), never 80%!
        assertTrue(summary.verifiedRecycledPct().compareTo(new BigDecimal("20.00")) < 0);
    }

    @Test
    @DisplayName("QA3 & FR8: Proxy Pattern strips confidential fields for PUBLIC and blocks cross-brand access")
    void qa3ProxyEnforcesConfidentialityAndCrossBrandIsolation() throws Exception {
        PassportVersionRepository mockRepo = Mockito.mock(PassportVersionRepository.class);
        ResilientPassportCacheService cacheService = new ResilientPassportCacheService(null, properties);
        DefaultPassportViewService realService = new DefaultPassportViewService(mockRepo, cacheService, objectMapper);
        AudienceProtectionPassportProxy proxy = new AudienceProtectionPassportProxy(realService);

        UUID shipmentLotId = UUID.randomUUID();
        DigitalProductPassportSnapshot snapshotWithSecrets = new DigitalProductPassportBuilder()
                .withIdentity("DPP-ST-100-LOT-1", 1, shipmentLotId, "LOT-1", "ST-100", "NORDIC-BRAND")
                .withMaterialComposition("Organic Tee", "100% Cotton", new BigDecimal("100.0"), BigDecimal.ZERO)
                .withAuditorConfidentialDetails(List.of(
                        new AuditorSupplierConfidentialDetail("SUP-1", "Mill 1", "FAC-1",
                                new BigDecimal("4.85"), "Secret Street 99", 1850)
                ))
                .build();

        String json = objectMapper.writeValueAsString(snapshotWithSecrets);
        PassportVersionEntity storedEntity = new PassportVersionEntity(
                UUID.randomUUID(), "DPP-ST-100-LOT-1", shipmentLotId, "ST-100", "NORDIC-BRAND",
                1, true, json, json, json, "\"etag1\"", "Initial publish"
        );
        Mockito.when(mockRepo.findByPassportUidAndCurrentTrue("DPP-ST-100-LOT-1"))
                .thenReturn(Optional.of(storedEntity));
        cacheService.putPublicPassport("DPP-ST-100-LOT-1", new CachedPublicPassport(json, "\"etag1\"", 1));

        // 1. Public caller receives 0 confidential fields
        PassportEnvelope publicView = proxy.getCurrentPassport("DPP-ST-100-LOT-1", CallerAudienceContext.publicConsumer());
        assertTrue(publicView.passport().confidentialAuditorDetails().isEmpty());

        // 2. Rival brand (ALPINE-BRAND) attempting to access NORDIC-BRAND passport is refused
        CallerAudienceContext rivalBrand = new CallerAudienceContext(AudienceRole.BRAND, "ALPINE-BRAND");
        assertThrows(ConfidentialAccessException.class,
                () -> proxy.getCurrentPassport("DPP-ST-100-LOT-1", rivalBrand));
    }

    @Test
    @DisplayName("QA4: Public passport is served from ResilientPassportCacheService when PostgreSQL database is down")
    void qa4PassportServedFromCacheWhenDatabaseIsDown() throws Exception {
        PassportVersionRepository downDatabaseRepo = Mockito.mock(PassportVersionRepository.class);
        Mockito.when(downDatabaseRepo.findByPassportUidAndCurrentTrue(Mockito.anyString()))
                .thenThrow(new RuntimeException("PostgreSQL Connection Refused - Database Down"));

        ResilientPassportCacheService cacheService = new ResilientPassportCacheService(null, properties);
        DefaultPassportViewService realService = new DefaultPassportViewService(downDatabaseRepo, cacheService, objectMapper);
        AudienceProtectionPassportProxy proxy = new AudienceProtectionPassportProxy(realService);

        DigitalProductPassportSnapshot cachedDpp = new DigitalProductPassportBuilder()
                .withIdentity("DPP-CACHED-99", 2, UUID.randomUUID(), "LOT-99", "ST-99", "NORDIC-BRAND")
                .withMaterialComposition("Cached Hoodie", "80% Cotton 20% Recycled Poly",
                        new BigDecimal("80.0"), new BigDecimal("20.0"))
                .build();

        cacheService.putPublicPassport(
                "DPP-CACHED-99",
                new CachedPublicPassport(objectMapper.writeValueAsString(cachedDpp), "\"etag-99\"", 2)
        );

        // Even though downDatabaseRepo throws on any DB call, PUBLIC request succeeds from cache
        PassportEnvelope result = proxy.getCurrentPassport("DPP-CACHED-99", CallerAudienceContext.publicConsumer());
        assertEquals("DPP-CACHED-99", result.passport().passportUid());
        assertEquals(2, result.versionNumber());
    }

    @Test
    @DisplayName("FR6 & QA5: Composite, Visitor, and Strategy patterns compute footprint by mass vs piece count")
    void footprintVisitorAndStrategiesComputeCorrectPerPieceValues() {
        LeafSourceLotNode fabricLot = new LeafSourceLotNode(
                UUID.randomUUID(), "LOT-FAB-1", "ST-1", "NORDIC-BRAND", UUID.randomUUID(),
                "RECEIVE", LotStatus.RECEIVED, new BigDecimal("100.0"), 1000,
                new BigDecimal("500.0"), new BigDecimal("50.0"),
                new BigDecimal("100.0"), BigDecimal.ZERO, true, false, null
        );

        // Child lot takes 50% of mass (50 kg) but only 25% of pieces (250 pieces)
        CompositeTransformedLotNode sewnLot = new CompositeTransformedLotNode(
                UUID.randomUUID(), "LOT-SEW-1", "ST-1", "NORDIC-BRAND", UUID.randomUUID(),
                "SEW", LotStatus.IN_PRODUCTION, new BigDecimal("50.0"), 250,
                new BigDecimal("100.0"), new BigDecimal("20.0"),
                new BigDecimal("100.0"), BigDecimal.ZERO, false, null,
                List.of(new LineageContributionEdge(fabricLot, "SEW", new BigDecimal("50.0"), 250))
        );

        FootprintAllocationStrategy massStrategy = new MassBasedAllocationStrategy();
        FootprintAllocationStrategy pieceStrategy = new PieceCountAllocationStrategy();

        FootprintSummary byMass = sewnLot.accept(new FootprintRollupVisitor(massStrategy, properties));
        FootprintSummary byPiece = sewnLot.accept(new FootprintRollupVisitor(pieceStrategy, properties));

        assertEquals("BY_MASS", byMass.allocationStrategyUsed());
        assertEquals("BY_PIECE_COUNT", byPiece.allocationStrategyUsed());
        // By Mass allocates 50% of parent's 500L water (250L) + 100L direct = 350L total
        assertEquals(new BigDecimal("350.0000"), byMass.totalWaterLiters());
        // By Piece allocates 25% of parent's 500L water (125L) + 100L direct = 225L total
        assertEquals(new BigDecimal("225.0000"), byPiece.totalWaterLiters());
    }

    @Test
    @DisplayName("FR2, FR4 & FR10: State pattern blocks quarantined/shipped illegal transitions and SHA-256 hash chain detects tampering")
    void statePatternAndHashChainVerifyIntegrity() {
        ReceivedState receivedState = new ReceivedState();
        InProductionState inProductionState = new InProductionState();
        QuarantinedState quarantinedState = new QuarantinedState();
        PackedState packedState = new PackedState();
        ShippedState shippedState = new ShippedState();

        // Received cannot jump directly to SHIP
        assertThrows(DomainRuleViolationException.class,
                () -> receivedState.validateAndTransition(LotEventType.SHIP, false));

        // Compliance violation moves lot into QUARANTINED
        assertEquals(LotStatus.QUARANTINED, inProductionState.validateAndTransition(LotEventType.CUT, true));

        // Quarantined lot blocks PACK or SHIP until CORRECTION event
        assertThrows(DomainRuleViolationException.class,
                () -> quarantinedState.validateAndTransition(LotEventType.PACK, false));
        assertEquals(LotStatus.IN_PRODUCTION, quarantinedState.validateAndTransition(LotEventType.CORRECTION, false));

        // Packed transitions to SHIPPED, and Shipped blocks further CUT/SEW
        assertEquals(LotStatus.SHIPPED, packedState.validateAndTransition(LotEventType.SHIP, false));
        assertThrows(DomainRuleViolationException.class,
                () -> shippedState.validateAndTransition(LotEventType.SEW, false));

        // SHA-256 Hash Chain determinism & tamper sensitivity
        HashChainService hashChainService = new HashChainService(null, null);
        UUID lotId = UUID.randomUUID();
        OffsetDateTime ts = OffsetDateTime.parse("2026-11-05T10:00:00Z");
        String h1 = hashChainService.computeEventHash(
                HashChainService.GENESIS_HASH, lotId, 1, LotEventType.RECEIVE, "RECEIVE",
                new BigDecimal("100.0"), new BigDecimal("100.0"), UnitOfMeasure.KG, ts);
        String h1Tampered = hashChainService.computeEventHash(
                HashChainService.GENESIS_HASH, lotId, 1, LotEventType.RECEIVE, "RECEIVE",
                new BigDecimal("100.0"), new BigDecimal("105.0"), UnitOfMeasure.KG, ts);
        assertNotEquals(h1, h1Tampered);
    }

    @Test
    @DisplayName("FR9: Adapter Pattern parses CSV cutting reports into CanonicalLotImportRow")
    void csvAdapterParsesRowsCorrectly() {
        UUID facId = UUID.randomUUID();
        String csv = "lotNumber,styleCode,brandTenantId,facilityId,eventType,processStep,materialDescription,fiberComposition,inputMassKg,outputMassKg,unit,outputPieces,claimedOrganicPct,claimedRecycledPct,waterLiters,energyKwh\n"
                + "LOT-CSV-1,ST-10,NORDIC-BRAND," + facId + ",RECEIVE,RECEIVE,Cotton Yarn,100% Cotton,100.0,100.0,KG,500,100.0,0.0,20.0,10.0\n";
        CsvCuttingReportAdapter adapter = new CsvCuttingReportAdapter();
        List<CanonicalLotImportRow> rows = adapter.parseRows(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
        assertEquals(1, rows.size());
        assertEquals("LOT-CSV-1", rows.get(0).lotNumber());
    }
}
