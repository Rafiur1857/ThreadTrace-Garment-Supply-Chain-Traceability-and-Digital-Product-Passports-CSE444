package com.threadtrace.party.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "parties")
public class PartyEntity {

    @Id
    private UUID id;

    @Column(name = "party_code", nullable = false, unique = true, length = 64)
    private String partyCode;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "party_type", nullable = false, length = 40)
    private PartyType partyType;

    @Column(name = "country_code", nullable = false, length = 8)
    private String countryCode;

    @Column(name = "public_region", nullable = false, length = 120)
    private String publicRegion;

    @Column(name = "brand_tenant_id", length = 64)
    private String brandTenantId;

    @Column(name = "unit_price_usd", precision = 12, scale = 4)
    private BigDecimal unitPriceUsd;

    @Column(name = "exact_address", length = 400)
    private String exactAddress;

    @Column(name = "worker_count")
    private Integer workerCount;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected PartyEntity() {
    }

    public PartyEntity(
            UUID id,
            String partyCode,
            String name,
            PartyType partyType,
            String countryCode,
            String publicRegion,
            String brandTenantId,
            BigDecimal unitPriceUsd,
            String exactAddress,
            Integer workerCount
    ) {
        this.id = id;
        this.partyCode = partyCode;
        this.name = name;
        this.partyType = partyType;
        this.countryCode = countryCode;
        this.publicRegion = publicRegion;
        this.brandTenantId = brandTenantId;
        this.unitPriceUsd = unitPriceUsd;
        this.exactAddress = exactAddress;
        this.workerCount = workerCount;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public String getPartyCode() { return partyCode; }
    public String getName() { return name; }
    public PartyType getPartyType() { return partyType; }
    public String getCountryCode() { return countryCode; }
    public String getPublicRegion() { return publicRegion; }
    public String getBrandTenantId() { return brandTenantId; }
    public BigDecimal getUnitPriceUsd() { return unitPriceUsd; }
    public String getExactAddress() { return exactAddress; }
    public Integer getWorkerCount() { return workerCount; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
