package com.threadtrace.lineage;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.config.ThreadTraceProperties.EvidenceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.FootprintConfig;
import com.threadtrace.common.config.ThreadTraceProperties.MassBalanceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.PassportConfig;
import com.threadtrace.common.config.ThreadTraceProperties.ViolationPolicy;
import com.threadtrace.common.error.DomainRuleViolationException;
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
import com.threadtrace.lineage.domain.LotLineageEdgeEntity;
import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.repository.LotEventRepository;
import com.threadtrace.lineage.repository.LotLineageEdgeRepository;
import com.threadtrace.lineage.repository.LotRepository;
import com.threadtrace.lineage.state.InProductionState;
import com.threadtrace.lineage.state.LotStateRegistry;
import com.threadtrace.lineage.state.PackedState;
import com.threadtrace.lineage.state.QuarantinedState;
import com.threadtrace.lineage.state.ReceivedState;
import com.threadtrace.lineage.state.ShippedState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LotEventCommandServiceTest {

    @Mock
    private LotRepository lotRepository;

    @Mock
    private LotEventRepository lotEventRepository;

    @Mock
    private LotLineageEdgeRepository lineageEdgeRepository;

    private LotStateRegistry stateRegistry;
    private HashChainService hashChainService;
    private LotEventCommandService service;

    @BeforeEach
    void setUp() {
        stateRegistry = new LotStateRegistry(List.of(
                new ReceivedState(),
                new InProductionState(),
                new PackedState(),
                new ShippedState(),
                new QuarantinedState()
        ));
        hashChainService = new HashChainService(lotRepository, lotEventRepository);
        service = buildService(ViolationPolicy.FLAG_QUARANTINE);
    }

    private LotEventCommandService buildService(ViolationPolicy policy) {
        ThreadTraceProperties props = new ThreadTraceProperties(
                new MassBalanceConfig(policy, Map.of("CUT", new BigDecimal("0.12"), "SEW", new BigDecimal("0.05"))),
                new FootprintConfig("BY_MASS", new BigDecimal("0.62"), new BigDecimal("0.0015"), Map.of()),
                new EvidenceConfig("LOCAL_DISK", "./target/test-evidence", 30, List.of("GOTS_ORGANIC")),
                new PassportConfig("http://localhost:8080", 3600, "Wash cold", "Recycle")
        );
        return new LotEventCommandService(
                lotRepository, lotEventRepository, lineageEdgeRepository, stateRegistry, hashChainService, props
        );
    }

    @Test
    @DisplayName("FR2 & FR10: receiveLot creates genesis hash-chained event and blocks duplicate lot numbers")
    void receiveLotCreatesGenesisHashAndRejectsDuplicate() {
        UUID facId = UUID.randomUUID();
        ReceiveLotCommand cmd = new ReceiveLotCommand(
                "LOT-RAW-100", "ST-DENIM", "NORDIC-BRAND", facId,
                "Organic Cotton Denim", "100% Organic Cotton",
                new BigDecimal("100.0000"), UnitOfMeasure.KG, new BigDecimal("100.0000"), 0,
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("10.0"), new BigDecimal("5.0"), "Received"
        );
        when(lotRepository.findByLotNumber("LOT-RAW-100")).thenReturn(Optional.empty());
        when(lotRepository.save(any(LotEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lotEventRepository.save(any(LotEventEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        LotEntity lot = service.receiveLot(cmd);
        assertEquals(LotStatus.RECEIVED, lot.getLifecycleStatus());
        assertEquals(64, lot.getLatestEventHash().length());
        verify(lotEventRepository).save(any(LotEventEntity.class));

        when(lotRepository.findByLotNumber("LOT-RAW-100")).thenReturn(Optional.of(lot));
        assertThrows(DomainRuleViolationException.class, () -> service.receiveLot(cmd));
    }

    @Test
    @DisplayName("FR4: recordStepEvent enforces <=12% cutting loss (FLAG_QUARANTINE vs BLOCK policy)")
    void recordStepEventEnforcesMassBalanceAndPolicies() {
        UUID lotId = UUID.randomUUID();
        UUID facId = UUID.randomUUID();
        String genesisHash = "a".repeat(64);
        LotEntity lot = new LotEntity(
                lotId, "LOT-CUT-TEST", "ST-1", "NORDIC-BRAND", facId,
                "Denim", "100% Cotton", LotStatus.RECEIVED, new BigDecimal("100.0"), UnitOfMeasure.KG,
                new BigDecimal("100.0"), 0, new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("100.00"), BigDecimal.ZERO, false, null, genesisHash
        );
        when(lotRepository.findById(lotId)).thenReturn(Optional.of(lot));
        when(lotEventRepository.countByLotId(lotId)).thenReturn(1);

        // 20% cutting loss (> 12% limit) under FLAG_QUARANTINE -> transitions to QUARANTINED & chains hash
        RecordLotStepCommand excessiveCut = new RecordLotStepCommand(
                lotId, LotEventType.CUT, "CUT", facId, null,
                new BigDecimal("100.0"), new BigDecimal("80.0"), UnitOfMeasure.KG,
                new BigDecimal("100.0"), new BigDecimal("80.0"), 300,
                BigDecimal.ZERO, new BigDecimal("12.0"), "Excess cutting scrap"
        );
        LotEventEntity evt = service.recordStepEvent(excessiveCut);
        assertEquals(2, evt.getSequenceNo());
        assertEquals(genesisHash, evt.getPrevEventHash());
        assertNotEquals(genesisHash, evt.getEventHash());
        assertEquals(LotStatus.QUARANTINED, lot.getLifecycleStatus());
        assertTrue(lot.isComplianceFlagged());

        // Under BLOCK policy -> throws DomainRuleViolationException
        LotEventCommandService blockingService = buildService(ViolationPolicy.BLOCK);
        DomainRuleViolationException ex = assertThrows(
                DomainRuleViolationException.class, () -> blockingService.recordStepEvent(excessiveCut));
        assertEquals("MASS_BALANCE_VIOLATION", ex.getRuleCode());
    }

    @Test
    @DisplayName("FR2 & FR4: splitLot creates 1->N children with lineage edges and mergeLots caps over-claimed recycled content")
    void splitAndMergeEnforceLineageAndClaimCaps() {
        UUID facId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        LotEntity parent = new LotEntity(
                parentId, "LOT-PARENT-1", "ST-1", "NORDIC-BRAND", facId,
                "Denim", "100% Cotton", LotStatus.RECEIVED, new BigDecimal("100.0"), UnitOfMeasure.KG,
                new BigDecimal("100.0"), 0, new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("100.00"), BigDecimal.ZERO, false, null, "b".repeat(64)
        );
        when(lotRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(lotEventRepository.countByLotId(parentId)).thenReturn(1);

        // 1->2 split (100 kg -> 55 kg + 40 kg = 5% cutting loss <= 12%)
        SplitLotCommand splitCmd = new SplitLotCommand(
                parentId, LotEventType.CUT, "CUT", facId, null,
                new BigDecimal("10.0"), new BigDecimal("20.0"),
                List.of(
                        new SplitChildSpec("LOT-CHILD-A", new BigDecimal("55.0"), UnitOfMeasure.KG, new BigDecimal("55.0"), 220),
                        new SplitChildSpec("LOT-CHILD-B", new BigDecimal("40.0"), UnitOfMeasure.KG, new BigDecimal("40.0"), 160)
                ),
                "Split into Jacket & Trouser panels"
        );
        List<LotEntity> children = service.splitLot(splitCmd);
        assertEquals(2, children.size());
        assertFalse(children.get(0).isComplianceFlagged());
        verify(lineageEdgeRepository, times(2)).save(any(LotLineageEdgeEntity.class));

        // Merge 2 parents: 100 kg (0% recycled) + 50 kg (30% recycled) -> max recycled cap = 10.00%
        UUID p1Id = UUID.randomUUID();
        UUID p2Id = UUID.randomUUID();
        LotEntity p1 = new LotEntity(
                p1Id, "LOT-M-1", "ST-2", "NORDIC-BRAND", facId, "Cotton", "100% Cotton",
                LotStatus.IN_PRODUCTION, new BigDecimal("100.0"), UnitOfMeasure.KG, new BigDecimal("100.0"), 400,
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), BigDecimal.ZERO,
                false, null, "c".repeat(64)
        );
        LotEntity p2 = new LotEntity(
                p2Id, "LOT-M-2", "ST-2", "NORDIC-BRAND", facId, "Poly", "30% Recycled Poly",
                LotStatus.IN_PRODUCTION, new BigDecimal("50.0"), UnitOfMeasure.KG, new BigDecimal("50.0"), 200,
                BigDecimal.ZERO, new BigDecimal("30.00"), BigDecimal.ZERO, new BigDecimal("30.00"),
                false, null, "d".repeat(64)
        );
        when(lotRepository.findById(p1Id)).thenReturn(Optional.of(p1));
        when(lotRepository.findById(p2Id)).thenReturn(Optional.of(p2));

        MergeLotsCommand overClaimMerge = new MergeLotsCommand(
                "LOT-MERGED-1", "ST-2", "NORDIC-BRAND", LotEventType.SEW, "SEW", facId, null,
                "Blended Jacket", "Cotton/Poly",
                List.of(
                        new MergeParentContribution(p1Id, new BigDecimal("100.0"), 400),
                        new MergeParentContribution(p2Id, new BigDecimal("50.0"), 200)
                ),
                new BigDecimal("147.0"), UnitOfMeasure.KG, new BigDecimal("147.0"), 600,
                new BigDecimal("50.00"), new BigDecimal("60.00"),
                new BigDecimal("5.0"), new BigDecimal("15.0"), "Merge test"
        );
        LotEntity merged = service.mergeLots(overClaimMerge);
        assertTrue(merged.isComplianceFlagged());
        assertEquals(LotStatus.QUARANTINED, merged.getLifecycleStatus());
        assertEquals(new BigDecimal("10.00"), merged.getVerifiedRecycledPct());
        assertTrue(merged.getComplianceFlagReason().contains("Over-claimed recycled content"));

        // Merging a QUARANTINED parent lot is refused
        when(lotRepository.findById(merged.getId())).thenReturn(Optional.of(merged));
        MergeLotsCommand quarantinedParentCmd = new MergeLotsCommand(
                "LOT-MERGED-BAD", "ST-2", "NORDIC-BRAND", LotEventType.SEW, "SEW", facId, null,
                "Bad", "Cotton", List.of(new MergeParentContribution(merged.getId(), new BigDecimal("50.0"), 100)),
                new BigDecimal("49.0"), UnitOfMeasure.KG, new BigDecimal("49.0"), 100,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "Should fail"
        );
        DomainRuleViolationException qEx = assertThrows(
                DomainRuleViolationException.class, () -> service.mergeLots(quarantinedParentCmd));
        assertEquals("MERGE_PARENT_QUARANTINED", qEx.getRuleCode());
    }
}
