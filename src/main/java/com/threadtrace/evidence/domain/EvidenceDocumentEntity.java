package com.threadtrace.evidence.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "evidence_documents")
public class EvidenceDocumentEntity {

    @Id
    private UUID id;

    @Column(name = "certificate_code", nullable = false, unique = true, length = 80)
    private String certificateCode;

    @Column(name = "party_id", nullable = false)
    private UUID partyId;

    @Column(name = "certificate_type", nullable = false, length = 64)
    private String certificateType;

    @Column(name = "issuer", nullable = false, length = 160)
    private String issuer;

    @Column(name = "scope_description", nullable = false, length = 400)
    private String scopeDescription;

    @Column(name = "certified_claim_type", nullable = false, length = 32)
    private String certifiedClaimType;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Column(name = "storage_key", nullable = false, length = 400)
    private String storageKey;

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private EvidenceStatus status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected EvidenceDocumentEntity() {
    }

    public EvidenceDocumentEntity(
            UUID id,
            String certificateCode,
            UUID partyId,
            String certificateType,
            String issuer,
            String scopeDescription,
            String certifiedClaimType,
            LocalDate validFrom,
            LocalDate validUntil,
            String storageKey,
            String fileName,
            String contentSha256,
            EvidenceStatus status
    ) {
        this.id = id;
        this.certificateCode = certificateCode;
        this.partyId = partyId;
        this.certificateType = certificateType;
        this.issuer = issuer;
        this.scopeDescription = scopeDescription;
        this.certifiedClaimType = certifiedClaimType;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.storageKey = storageKey;
        this.fileName = fileName;
        this.contentSha256 = contentSha256;
        this.status = status;
        this.createdAt = OffsetDateTime.now();
    }

    public void updateStatus(EvidenceStatus newStatus) {
        this.status = newStatus;
    }

    public void updateValidityDates(LocalDate validFrom, LocalDate validUntil, EvidenceStatus status) {
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.status = status;
    }

    public UUID getId() { return id; }
    public String getCertificateCode() { return certificateCode; }
    public UUID getPartyId() { return partyId; }
    public String getCertificateType() { return certificateType; }
    public String getIssuer() { return issuer; }
    public String getScopeDescription() { return scopeDescription; }
    public String getCertifiedClaimType() { return certifiedClaimType; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidUntil() { return validUntil; }
    public String getStorageKey() { return storageKey; }
    public String getFileName() { return fileName; }
    public String getContentSha256() { return contentSha256; }
    public EvidenceStatus getStatus() { return status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
