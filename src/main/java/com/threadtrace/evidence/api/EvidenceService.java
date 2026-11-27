package com.threadtrace.evidence.api;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.common.error.ResourceNotFoundException;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class EvidenceService {

    private final EvidenceDocumentRepository evidenceRepository;
    private final LotEvidenceLinkRepository linkRepository;
    private final EvidenceStoragePort storagePort;
    private final ApplicationEventPublisher eventPublisher;
    private final ThreadTraceProperties properties;

    public EvidenceService(
            EvidenceDocumentRepository evidenceRepository,
            LotEvidenceLinkRepository linkRepository,
            EvidenceStoragePort storagePort,
            ApplicationEventPublisher eventPublisher,
            ThreadTraceProperties properties) {
        this.evidenceRepository = evidenceRepository;
        this.linkRepository = linkRepository;
        this.storagePort = storagePort;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    public record RegisterEvidenceCommand(
            @NotBlank String certificateCode,
            @NotNull UUID partyId,
            @NotBlank String certificateType,
            @NotBlank String issuer,
            @NotBlank String scopeDescription,
            @NotBlank String certifiedClaimType,
            @NotNull LocalDate validFrom,
            @NotNull LocalDate validUntil,
            @NotBlank String fileName,
            @NotBlank String fileContentText) {
    }

    @Transactional
    public EvidenceDocumentEntity registerEvidence(RegisterEvidenceCommand cmd) {
        if (!properties.evidence().supportedCertificateTypes().contains(cmd.certificateType().toUpperCase())) {
            throw new DomainRuleViolationException(
                    "UNSUPPORTED_CERTIFICATE_TYPE",
                    "Certificate type '" + cmd.certificateType() + "' is not configured in supportedCertificateTypes.");
        }
        StoredFileMetadata stored = storagePort.storeCertificateFile(
                cmd.certificateCode(),
                cmd.fileName(),
                cmd.fileContentText().getBytes(StandardCharsets.UTF_8));

        EvidenceStatus initialStatus = evaluateStatus(cmd.validUntil(), LocalDate.now());
        EvidenceDocumentEntity entity = new EvidenceDocumentEntity(
                UUID.randomUUID(),
                cmd.certificateCode(),
                cmd.partyId(),
                cmd.certificateType().toUpperCase(),
                cmd.issuer(),
                cmd.scopeDescription(),
                cmd.certifiedClaimType().toUpperCase(),
                cmd.validFrom(),
                cmd.validUntil(),
                stored.storageKey(),
                cmd.fileName(),
                stored.sha256Hex(),
                initialStatus);
        evidenceRepository.save(entity);
        return entity;
    }

    @Transactional
    public LotEvidenceLinkEntity attachEvidenceToLot(UUID lotId, UUID evidenceId) {
        if (!evidenceRepository.existsById(evidenceId)) {
            throw new ResourceNotFoundException("Evidence document not found: " + evidenceId);
        }
        return linkRepository.findByLotId(lotId).stream()
                .filter(existing -> evidenceId.equals(existing.getEvidenceId()))
                .findFirst()
                .orElseGet(() -> linkRepository.save(new LotEvidenceLinkEntity(UUID.randomUUID(), lotId, evidenceId)));
    }

    @Transactional
    public int scanAndPublishExpiryEvents(LocalDate referenceDate) {
        int warningDays = properties.evidence().expiryWarningDays();
        LocalDate warningThreshold = referenceDate.plusDays(warningDays);
        List<EvidenceDocumentEntity> candidates = evidenceRepository.findByValidUntilLessThanEqual(warningThreshold);
        int eventsPublished = 0;

        for (EvidenceDocumentEntity doc : candidates) {
            if (doc.getValidUntil().isBefore(referenceDate)) {
                doc.updateStatus(EvidenceStatus.EXPIRED);
                evidenceRepository.save(doc);
                List<UUID> linkedLots = linkRepository.findByEvidenceId(doc.getId())
                        .stream()
                        .map(LotEvidenceLinkEntity::getLotId)
                        .toList();
                eventPublisher.publishEvent(new EvidenceExpiredEvent(
                        doc.getId(),
                        doc.getCertificateCode(),
                        doc.getCertifiedClaimType(),
                        doc.getValidUntil(),
                        linkedLots));
                eventsPublished++;
            } else {
                long daysRemaining = ChronoUnit.DAYS.between(referenceDate, doc.getValidUntil());
                doc.updateStatus(EvidenceStatus.EXPIRING_SOON);
                evidenceRepository.save(doc);
                eventPublisher.publishEvent(new EvidenceExpiringSoonEvent(
                        doc.getId(),
                        doc.getCertificateCode(),
                        doc.getCertificateType(),
                        doc.getPartyId(),
                        doc.getValidUntil(),
                        daysRemaining));
                eventsPublished++;
            }
        }
        return eventsPublished;
    }

    @Transactional(readOnly = true)
    public LotEvidenceSnapshot inspectEvidenceForLot(UUID lotId) {
        List<LotEvidenceLinkEntity> links = linkRepository.findByLotId(lotId);
        LocalDate today = LocalDate.now();
        boolean validOrganic = false;
        boolean validRecycled = false;
        boolean hasExpired = false;
        List<String> activeCodes = new ArrayList<>();
        List<String> expiredCodes = new ArrayList<>();

        for (LotEvidenceLinkEntity link : links) {
            EvidenceDocumentEntity doc = evidenceRepository.findById(link.getEvidenceId()).orElse(null);
            if (doc == null) {
                continue;
            }
            if (doc.getValidUntil().isBefore(today) || doc.getStatus() == EvidenceStatus.EXPIRED) {
                hasExpired = true;
                expiredCodes.add(doc.getCertificateCode());
            } else {
                activeCodes.add(doc.getCertificateCode());
                if ("ORGANIC".equalsIgnoreCase(doc.getCertifiedClaimType())) {
                    validOrganic = true;
                }
                if ("RECYCLED".equalsIgnoreCase(doc.getCertifiedClaimType())) {
                    validRecycled = true;
                }
            }
        }
        return new LotEvidenceSnapshot(validOrganic, validRecycled, hasExpired, activeCodes, expiredCodes);
    }

    @Transactional(readOnly = true)
    public Page<EvidenceDocumentEntity> listEvidence(Pageable pageable) {
        return evidenceRepository.findAll(pageable);
    }

    private EvidenceStatus evaluateStatus(LocalDate validUntil, LocalDate today) {
        if (validUntil.isBefore(today)) {
            return EvidenceStatus.EXPIRED;
        }
        long days = ChronoUnit.DAYS.between(today, validUntil);
        if (days <= properties.evidence().expiryWarningDays()) {
            return EvidenceStatus.EXPIRING_SOON;
        }
        return EvidenceStatus.ACTIVE;
    }
}
