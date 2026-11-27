package com.threadtrace.passport.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "passport_versions")
public class PassportVersionEntity {

    @Id
    private UUID id;

    @Column(name = "passport_uid", nullable = false, length = 80)
    private String passportUid;

    @Column(name = "shipment_lot_id", nullable = false)
    private UUID shipmentLotId;

    @Column(name = "style_code", nullable = false, length = 64)
    private String styleCode;

    @Column(name = "brand_tenant_id", nullable = false, length = 64)
    private String brandTenantId;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "is_current", nullable = false)
    private boolean current;

    @Column(name = "public_json", nullable = false, columnDefinition = "TEXT")
    private String publicJson;

    @Column(name = "brand_json", nullable = false, columnDefinition = "TEXT")
    private String brandJson;

    @Column(name = "auditor_json", nullable = false, columnDefinition = "TEXT")
    private String auditorJson;

    @Column(name = "etag_hash", nullable = false, length = 64)
    private String etagHash;

    @Column(name = "published_reason", nullable = false, length = 255)
    private String publishedReason;

    @Column(name = "published_at", nullable = false)
    private OffsetDateTime publishedAt;

    protected PassportVersionEntity() {
    }

    public PassportVersionEntity(
            UUID id,
            String passportUid,
            UUID shipmentLotId,
            String styleCode,
            String brandTenantId,
            Integer versionNumber,
            boolean current,
            String publicJson,
            String brandJson,
            String auditorJson,
            String etagHash,
            String publishedReason
    ) {
        this.id = id;
        this.passportUid = passportUid;
        this.shipmentLotId = shipmentLotId;
        this.styleCode = styleCode;
        this.brandTenantId = brandTenantId;
        this.versionNumber = versionNumber;
        this.current = current;
        this.publicJson = publicJson;
        this.brandJson = brandJson;
        this.auditorJson = auditorJson;
        this.etagHash = etagHash;
        this.publishedReason = publishedReason;
        this.publishedAt = OffsetDateTime.now();
    }

    public void markSuperseded() {
        this.current = false;
    }

    public UUID getId() { return id; }
    public String getPassportUid() { return passportUid; }
    public UUID getShipmentLotId() { return shipmentLotId; }
    public String getStyleCode() { return styleCode; }
    public String getBrandTenantId() { return brandTenantId; }
    public Integer getVersionNumber() { return versionNumber; }
    public boolean isCurrent() { return current; }
    public String getPublicJson() { return publicJson; }
    public String getBrandJson() { return brandJson; }
    public String getAuditorJson() { return auditorJson; }
    public String getEtagHash() { return etagHash; }
    public String getPublishedReason() { return publishedReason; }
    public OffsetDateTime getPublishedAt() { return publishedAt; }
}
