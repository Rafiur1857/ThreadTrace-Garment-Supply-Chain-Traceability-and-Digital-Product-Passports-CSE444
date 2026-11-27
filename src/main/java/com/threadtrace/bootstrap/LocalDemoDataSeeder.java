package com.threadtrace.bootstrap;

import com.threadtrace.evidence.api.EvidenceService;
import com.threadtrace.integrity.api.HashChainService;
import com.threadtrace.lineage.api.LotEventCommandService;
import com.threadtrace.lineage.api.LotEventCommandService.MergeLotsCommand;
import com.threadtrace.lineage.api.LotEventCommandService.MergeParentContribution;
import com.threadtrace.lineage.api.LotEventCommandService.ReceiveLotCommand;
import com.threadtrace.lineage.api.LotEventCommandService.RecordLotStepCommand;
import com.threadtrace.lineage.api.LotEventCommandService.SplitChildSpec;
import com.threadtrace.lineage.api.LotEventCommandService.SplitLotCommand;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventEntity;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.repository.LotEventRepository;
import com.threadtrace.lineage.repository.LotRepository;
import com.threadtrace.passport.api.PassportPublicationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Local-profile bootstrap seeder (H2 + Caffeine, zero Docker/Postgres/Redis).
 * Placed in {@code com.threadtrace.bootstrap} to preserve strict C6 ArchUnit module boundaries.
 */
@Component
@Profile("local")
public class LocalDemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalDemoDataSeeder.class);

    public static final UUID FAC_NAR_SPIN1 = UUID.fromString("22222222-2222-2222-2222-222222222201");
    public static final UUID FAC_GAZ_SEW1 = UUID.fromString("22222222-2222-2222-2222-222222222202");
    public static final UUID FAC_CTG_KNIT1 = UUID.fromString("22222222-2222-2222-2222-222222222203");

    public static final UUID EVD_GOTS_OK = UUID.fromString("33333333-3333-3333-3333-333333333301");
    public static final UUID EVD_GRS_OK = UUID.fromString("33333333-3333-3333-3333-333333333302");
    public static final UUID EVD_EXP_900 = UUID.fromString("33333333-3333-3333-3333-333333333303");

    private final LotEventCommandService lotEventCommandService;
    private final EvidenceService evidenceService;
    private final PassportPublicationService passportPublicationService;
    private final LotRepository lotRepository;
    private final LotEventRepository lotEventRepository;
    private final HashChainService hashChainService;

    public LocalDemoDataSeeder(
            LotEventCommandService lotEventCommandService,
            EvidenceService evidenceService,
            PassportPublicationService passportPublicationService,
            LotRepository lotRepository,
            LotEventRepository lotEventRepository,
            HashChainService hashChainService
    ) {
        this.lotEventCommandService = lotEventCommandService;
        this.evidenceService = evidenceService;
        this.passportPublicationService = passportPublicationService;
        this.lotRepository = lotRepository;
        this.lotEventRepository = lotEventRepository;
        this.hashChainService = hashChainService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (lotRepository.findByLotNumber("LOT-CTN-104").isPresent()) {
            return;
        }

        // ------------------------------------------------------------------
        // 1. Valid Multi-Level Lineage: LOT-YARN-101 -> LOT-FAB-102 -> LOT-CUT-103 -> LOT-CTN-104
        // ------------------------------------------------------------------
        LotEntity yarn = lotEventCommandService.receiveLot(new ReceiveLotCommand(
                "LOT-YARN-101", "ST-100", "NORDIC-BRAND", FAC_NAR_SPIN1,
                "Organic Combed Cotton Yarn", "100% GOTS Organic Cotton",
                new BigDecimal("100.0000"), UnitOfMeasure.KG, new BigDecimal("100.0000"), 0,
                new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("180.0000"), new BigDecimal("45.0000"),
                "Received raw organic cotton yarn at Padma Spinning Unit 1"
        ));
        evidenceService.attachEvidenceToLot(yarn.getId(), EVD_GOTS_OK);

        // Level 2: Spinning/Knitting -> Fabric Lot (LOT-FAB-102, 3% loss <= 4% WEAVING_KNITTING limit)
        LotEntity fabric = lotEventCommandService.splitLot(new SplitLotCommand(
                yarn.getId(), LotEventType.WASH_DYE, "WEAVING_KNITTING", FAC_NAR_SPIN1, null,
                new BigDecimal("220.0000"), new BigDecimal("60.0000"),
                List.of(new SplitChildSpec("LOT-FAB-102", new BigDecimal("97.0000"),
                        UnitOfMeasure.KG, new BigDecimal("97.0000"), 0)),
                "Knitted and dyed into organic cotton jersey fabric"
        )).get(0);

        // Level 3: Cutting -> Cut Panels (LOT-CUT-103, ~8.25% loss <= 12% CUT limit)
        LotEntity cutPanels = lotEventCommandService.splitLot(new SplitLotCommand(
                fabric.getId(), LotEventType.CUT, "CUT", FAC_GAZ_SEW1, null,
                BigDecimal.ZERO, new BigDecimal("35.0000"),
                List.of(new SplitChildSpec("LOT-CUT-103", new BigDecimal("89.0000"),
                        UnitOfMeasure.KG, new BigDecimal("89.0000"), 400)),
                "Cut into 400 organic cotton t-shirt panel sets"
        )).get(0);

        // Level 4: Sewing & Packing -> Export Carton (LOT-CTN-104, ~1.12% loss <= 3% SEW limit)
        LotEntity carton = lotEventCommandService.splitLot(new SplitLotCommand(
                cutPanels.getId(), LotEventType.SEW, "SEW", FAC_GAZ_SEW1, null,
                new BigDecimal("40.0000"), new BigDecimal("50.0000"),
                List.of(new SplitChildSpec("LOT-CTN-104", new BigDecimal("88.0000"),
                        UnitOfMeasure.PIECES, new BigDecimal("88.0000"), 400)),
                "Sewn, finished, and packed into export carton LOT-CTN-104"
        )).get(0);

        // Transition LOT-CTN-104 -> PACKED -> SHIPPED
        lotEventCommandService.recordStepEvent(new RecordLotStepCommand(
                carton.getId(), LotEventType.PACK, "PACK", FAC_GAZ_SEW1, null,
                new BigDecimal("88.0000"), new BigDecimal("88.0000"), UnitOfMeasure.PIECES,
                new BigDecimal("88.0000"), new BigDecimal("88.0000"), 400,
                BigDecimal.ZERO, new BigDecimal("5.0000"), "Packed into export carton"
        ));
        lotEventCommandService.recordStepEvent(new RecordLotStepCommand(
                carton.getId(), LotEventType.SHIP, "SHIP", FAC_GAZ_SEW1, null,
                new BigDecimal("88.0000"), new BigDecimal("88.0000"), UnitOfMeasure.PIECES,
                new BigDecimal("88.0000"), new BigDecimal("88.0000"), 400,
                BigDecimal.ZERO, new BigDecimal("8.0000"), "Shipped to Nordic retail buyer"
        ));

        // Publish DPP-ST-100-LOT-CTN-104 v1 & v2 so FR7 Version Selector (v1, v2) works immediately (pre-warmed in Caffeine!)
        passportPublicationService.publishOrUpdatePassport(
                carton.getId(), "BY_MASS",
                Map.of("originProgram", "Bangladesh Green Supply Chain 2026"),
                "LOCAL_DEMO_INITIAL_PUBLISH_V1"
        );
        passportPublicationService.publishOrUpdatePassport(
                carton.getId(), "BY_MASS",
                Map.of(
                        "originProgram", "Bangladesh Green Supply Chain 2026",
                        "euEsprCompliance", "EU ESPR Digital Product Passport Ready",
                        "repairabilityScore", "9.1 / 10 (Reinforced Seams)"
                ),
                "LOCAL_DEMO_CIRCULARITY_UPDATE_V2"
        );

        // ------------------------------------------------------------------
        // 2. Second Brand (ALPINE-BRAND) Lot & Passport for QA3 Cross-Brand 403 Testing
        // ------------------------------------------------------------------
        LotEntity alpineRaw = lotEventCommandService.receiveLot(new ReceiveLotCommand(
                "LOT-ALP-101", "ST-ALP", "ALPINE-BRAND", FAC_CTG_KNIT1,
                "Alpine Performance Knit", "70% Organic Cotton / 30% Recycled Poly",
                new BigDecimal("120.0000"), UnitOfMeasure.KG, new BigDecimal("120.0000"), 500,
                new BigDecimal("70.00"), new BigDecimal("30.00"),
                new BigDecimal("140.0000"), new BigDecimal("38.0000"),
                "Received at Chattogram Eco Knit Plant"
        ));
        evidenceService.attachEvidenceToLot(alpineRaw.getId(), EVD_GOTS_OK);
        evidenceService.attachEvidenceToLot(alpineRaw.getId(), EVD_GRS_OK);

        LotEntity alpineCarton = lotEventCommandService.splitLot(new SplitLotCommand(
                alpineRaw.getId(), LotEventType.PACK, "PACK", FAC_CTG_KNIT1, null,
                BigDecimal.ZERO, new BigDecimal("12.0000"),
                List.of(new SplitChildSpec("LOT-ALP-CTN-102", new BigDecimal("119.0000"),
                        UnitOfMeasure.PIECES, new BigDecimal("119.0000"), 500)),
                "Packed Alpine brand export carton"
        )).get(0);
        passportPublicationService.publishOrUpdatePassport(
                alpineCarton.getId(), "BY_MASS", Map.of(), "LOCAL_ALPINE_PUBLISH"
        );

        // ------------------------------------------------------------------
        // 3. The 4 QA2 Compliance Scenarios
        // ------------------------------------------------------------------

        // QA2 #1: Over-claimed Recycled Content Merge (claims 80% recycled from 30% certified input)
        LotEntity grsInput = lotEventCommandService.receiveLot(new ReceiveLotCommand(
                "LOT-GRS-201", "ST-200", "NORDIC-BRAND", FAC_NAR_SPIN1,
                "30% Recycled Cotton Blend Fabric", "70% Cotton / 30% Recycled Cotton",
                new BigDecimal("100.0000"), UnitOfMeasure.KG, new BigDecimal("100.0000"), 400,
                BigDecimal.ZERO, new BigDecimal("30.00"),
                new BigDecimal("90.0000"), new BigDecimal("25.0000"),
                "GRS 30% recycled input lot"
        ));
        evidenceService.attachEvidenceToLot(grsInput.getId(), EVD_GRS_OK);
        LotEntity overClaimed = lotEventCommandService.mergeLots(new MergeLotsCommand(
                "LOT-OVERCLAIM-202", "ST-200", "NORDIC-BRAND", LotEventType.SEW, "SEW", FAC_GAZ_SEW1, null,
                "Over-claimed Recycled Hoodie", "80% Claimed Recycled Blend",
                List.of(new MergeParentContribution(grsInput.getId(), new BigDecimal("100.0000"), 400)),
                new BigDecimal("98.0000"), UnitOfMeasure.PIECES, new BigDecimal("98.0000"), 400,
                BigDecimal.ZERO, new BigDecimal("80.00"),
                new BigDecimal("20.0000"), new BigDecimal("15.0000"),
                "Planted QA2 #1: claims 80% recycled from 30% input"
        ));
        passportPublicationService.publishOrUpdatePassport(
                overClaimed.getId(), "BY_MASS", Map.of(), "QA2_OVERCLAIM_DEMO"
        );

        // QA2 #2: Expired Certificate (CERT-EXP-900 expired 2025-01-15) attached to LOT-EXPCERT-301
        LotEntity expiredCertLot = lotEventCommandService.receiveLot(new ReceiveLotCommand(
                "LOT-EXPCERT-301", "ST-300", "NORDIC-BRAND", FAC_NAR_SPIN1,
                "Organic Cotton Jersey (Expired Cert)", "100% Claimed Organic Cotton",
                new BigDecimal("80.0000"), UnitOfMeasure.KG, new BigDecimal("80.0000"), 320,
                new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("100.0000"), new BigDecimal("30.0000"),
                "Planted QA2 #2: backed only by expired CERT-EXP-900"
        ));
        evidenceService.attachEvidenceToLot(expiredCertLot.getId(), EVD_EXP_900);
        passportPublicationService.publishOrUpdatePassport(
                expiredCertLot.getId(), "BY_MASS", Map.of(), "QA2_EXPIRED_CERT_DEMO"
        );

        // QA2 #3: Cutting Loss > 12% Limit (100 kg -> 80 kg = 20% cutting loss)
        LotEntity highLossLot = lotEventCommandService.receiveLot(new ReceiveLotCommand(
                "LOT-HIGHLOSS-401", "ST-400", "NORDIC-BRAND", FAC_GAZ_SEW1,
                "Heavyweight Twill Roll", "100% Cotton Twill",
                new BigDecimal("100.0000"), UnitOfMeasure.KG, new BigDecimal("100.0000"), 0,
                BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("40.0000"), new BigDecimal("12.0000"),
                "Planted QA2 #3 base lot"
        ));
        lotEventCommandService.recordStepEvent(new RecordLotStepCommand(
                highLossLot.getId(), LotEventType.CUT, "CUT", FAC_GAZ_SEW1, null,
                new BigDecimal("100.0000"), new BigDecimal("80.0000"), UnitOfMeasure.KG,
                new BigDecimal("100.0000"), new BigDecimal("80.0000"), 250,
                BigDecimal.ZERO, new BigDecimal("15.0000"),
                "Planted QA2 #3: 20% cutting loss exceeds 12% cap -> QUARANTINED"
        ));

        // QA2 #4: Orphan Lot (LOT-ORPHAN-501: starts at CUT with no RECEIVE event and no parent lineage)
        UUID orphanId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        String orphanHash = hashChainService.computeEventHash(
                HashChainService.GENESIS_HASH, orphanId, 1, LotEventType.CUT, "CUT",
                new BigDecimal("50.0000"), new BigDecimal("48.0000"), UnitOfMeasure.KG, now
        );
        LotEntity orphanLot = new LotEntity(
                orphanId, "LOT-ORPHAN-501", "ST-500", "NORDIC-BRAND", FAC_GAZ_SEW1,
                "Unverified Cut Panels (Orphan)", "100% Claimed Organic Cotton",
                LotStatus.IN_PRODUCTION, new BigDecimal("48.0000"), UnitOfMeasure.KG,
                new BigDecimal("48.0000"), 200,
                new BigDecimal("100.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO,
                false, null, orphanHash
        );
        lotRepository.save(orphanLot);
        lotEventRepository.save(new LotEventEntity(
                UUID.randomUUID(), orphanId, 1, LotEventType.CUT, "CUT", FAC_GAZ_SEW1, null,
                new BigDecimal("50.0000"), new BigDecimal("48.0000"), UnitOfMeasure.KG,
                new BigDecimal("50.0000"), new BigDecimal("48.0000"), 200,
                BigDecimal.ZERO, new BigDecimal("8.0000"),
                "Planted QA2 #4: orphan CUT event without RECEIVE or parent lineage",
                HashChainService.GENESIS_HASH, orphanHash, now
        ));
        passportPublicationService.publishOrUpdatePassport(
                orphanId, "BY_MASS", Map.of(), "QA2_ORPHAN_DEMO"
        );

        log.info("LocalDemoDataSeeder finished: DPP-ST-100-LOT-CTN-104, DPP-ST-ALP-LOT-ALP-CTN-102, and all 4 QA2 scenarios seeded on H2 + Caffeine.");
    }
}
