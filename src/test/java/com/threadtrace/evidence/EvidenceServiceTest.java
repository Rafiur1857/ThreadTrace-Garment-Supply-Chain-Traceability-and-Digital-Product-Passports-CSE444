package com.threadtrace.evidence;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.config.ThreadTraceProperties.EvidenceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.FootprintConfig;
import com.threadtrace.common.config.ThreadTraceProperties.MassBalanceConfig;
import com.threadtrace.common.config.ThreadTraceProperties.PassportConfig;
import com.threadtrace.common.config.ThreadTraceProperties.ViolationPolicy;
import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.evidence.api.EvidenceService;
import com.threadtrace.evidence.api.EvidenceService.RegisterEvidenceCommand;
import com.threadtrace.evidence.domain.EvidenceDocumentEntity;
import com.threadtrace.evidence.domain.EvidenceStatus;
import com.threadtrace.evidence.domain.LotEvidenceLinkEntity;
import com.threadtrace.evidence.event.EvidenceExpiredEvent;
import com.threadtrace.evidence.event.EvidenceExpiringSoonEvent;
import com.threadtrace.evidence.port.EvidenceStoragePort;
import com.threadtrace.evidence.port.EvidenceStoragePort.StoredFileMetadata;
import com.threadtrace.evidence.repository.EvidenceDocumentRepository;
import com.threadtrace.evidence.repository.LotEvidenceLinkRepository;
import com.threadtrace.massbalance.visitor.CertifiedClaimRollupVisitor.LotEvidenceSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvidenceServiceTest {

    @Mock
    private EvidenceDocumentRepository evidenceRepository;

    @Mock
    private LotEvidenceLinkRepository linkRepository;

    @Mock
    private EvidenceStoragePort storagePort;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private EvidenceService evidenceService;

    @BeforeEach
    void setUp() {
        ThreadTraceProperties properties = new ThreadTraceProperties(
                new MassBalanceConfig(ViolationPolicy.FLAG_QUARANTINE, Map.of("CUT", new BigDecimal("0.12"))),
                new FootprintConfig("BY_MASS", new BigDecimal("0.62"), new BigDecimal("0.0015"), Map.of()),
                new EvidenceConfig("LOCAL_DISK", "./target/test-evidence", 30,
                        List.of("GOTS_ORGANIC", "GRS_RECYCLED", "OEKO_TEX_100")),
                new PassportConfig("http://localhost:8080", 3600, "Wash cold", "Recycle")
        );
        evidenceService = new EvidenceService(evidenceRepository, linkRepository, storagePort, eventPublisher, properties);
    }

    @Test
    @DisplayName("FR5 & QA5: Registers configured certificate types, stores SHA-256 file, and rejects unconfigured types")
    void registerEvidenceValidatesCertificateType() {
        UUID partyId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        RegisterEvidenceCommand validCmd = new RegisterEvidenceCommand(
                "CERT-GOTS-2027", partyId, "gots_organic", "Control Union",
                "Organic Cotton Denim", "ORGANIC", today.minusDays(10), today.plusDays(120),
                "gots.pdf", "GOTS certificate payload"
        );
        when(storagePort.storeCertificateFile(eq("CERT-GOTS-2027"), eq("gots.pdf"), any()))
                .thenReturn(new StoredFileMetadata("CERT-GOTS-2027/gots.pdf", "a".repeat(64), 24L));
        when(evidenceRepository.save(any(EvidenceDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        EvidenceDocumentEntity saved = evidenceService.registerEvidence(validCmd);
        assertEquals("GOTS_ORGANIC", saved.getCertificateType());
        assertEquals(EvidenceStatus.ACTIVE, saved.getStatus());

        RegisterEvidenceCommand unsupported = new RegisterEvidenceCommand(
                "CERT-UNKNOWN", partyId, "UNKNOWN_STD", "Issuer",
                "Scope", "ORGANIC", today, today.plusDays(90), "x.pdf", "body"
        );
        DomainRuleViolationException ex = assertThrows(
                DomainRuleViolationException.class, () -> evidenceService.registerEvidence(unsupported));
        assertEquals("UNSUPPORTED_CERTIFICATE_TYPE", ex.getRuleCode());
    }

    @Test
    @DisplayName("FR5 & Observer Pattern: Publishes 30-day expiring-soon and expired events and inspects lot evidence")
    void scanExpiryEventsAndInspectEvidenceForLot() {
        LocalDate refDate = LocalDate.of(2026, 11, 20);
        UUID lotId = UUID.randomUUID();
        UUID partyId = UUID.randomUUID();

        EvidenceDocumentEntity expiredDoc = new EvidenceDocumentEntity(
                UUID.randomUUID(), "CERT-EXP-1", partyId, "GOTS_ORGANIC", "CU",
                "Organic Yarn", "ORGANIC", refDate.minusDays(400), refDate.minusDays(5),
                "k1", "exp.pdf", "b".repeat(64), EvidenceStatus.ACTIVE
        );
        EvidenceDocumentEntity soonDoc = new EvidenceDocumentEntity(
                UUID.randomUUID(), "CERT-SOON-2", partyId, "GRS_RECYCLED", "SGS",
                "Recycled Poly", "RECYCLED", refDate.minusDays(340), refDate.plusDays(15),
                "k2", "soon.pdf", "c".repeat(64), EvidenceStatus.ACTIVE
        );

        when(evidenceRepository.findByValidUntilLessThanEqual(refDate.plusDays(30)))
                .thenReturn(List.of(expiredDoc, soonDoc));
        when(linkRepository.findByEvidenceId(expiredDoc.getId()))
                .thenReturn(List.of(new LotEvidenceLinkEntity(UUID.randomUUID(), lotId, expiredDoc.getId())));

        int published = evidenceService.scanAndPublishExpiryEvents(refDate);
        assertEquals(2, published);
        assertEquals(EvidenceStatus.EXPIRED, expiredDoc.getStatus());
        assertEquals(EvidenceStatus.EXPIRING_SOON, soonDoc.getStatus());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, times(2)).publishEvent(eventCaptor.capture());
        assertTrue(eventCaptor.getAllValues().stream().anyMatch(e -> e instanceof EvidenceExpiredEvent));
        assertTrue(eventCaptor.getAllValues().stream().anyMatch(e -> e instanceof EvidenceExpiringSoonEvent));

        // Attaching missing evidence throws 404
        UUID missingId = UUID.randomUUID();
        when(evidenceRepository.existsById(missingId)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> evidenceService.attachEvidenceToLot(lotId, missingId));

        // Inspect evidence snapshot separates active recycled vs expired organic
        LocalDate future = LocalDate.now().plusDays(10);
        EvidenceDocumentEntity activeRec = new EvidenceDocumentEntity(
                UUID.randomUUID(), "CERT-GRS-OK", partyId, "GRS_RECYCLED", "SGS",
                "Recycled", "RECYCLED", LocalDate.now().minusDays(10), future,
                "k3", "grs.pdf", "d".repeat(64), EvidenceStatus.ACTIVE
        );
        when(linkRepository.findByLotId(lotId)).thenReturn(List.of(
                new LotEvidenceLinkEntity(UUID.randomUUID(), lotId, expiredDoc.getId()),
                new LotEvidenceLinkEntity(UUID.randomUUID(), lotId, activeRec.getId())
        ));
        when(evidenceRepository.findById(expiredDoc.getId())).thenReturn(Optional.of(expiredDoc));
        when(evidenceRepository.findById(activeRec.getId())).thenReturn(Optional.of(activeRec));

        LotEvidenceSnapshot snap = evidenceService.inspectEvidenceForLot(lotId);
        assertFalse(snap.hasValidOrganicCert());
        assertTrue(snap.hasValidRecycledCert());
        assertTrue(snap.hasExpiredCert());
        assertEquals(List.of("CERT-GRS-OK"), snap.activeCertCodes());
        assertEquals(List.of("CERT-EXP-1"), snap.expiredCertCodes());
    }
}
