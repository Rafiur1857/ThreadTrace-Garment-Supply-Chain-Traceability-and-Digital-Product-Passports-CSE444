package com.threadtrace.party.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "facilities")
public class FacilityEntity {

    @Id
    private UUID id;

    @Column(name = "party_id", nullable = false)
    private UUID partyId;

    @Column(name = "facility_code", nullable = false, unique = true, length = 64)
    private String facilityCode;

    @Column(name = "facility_name", nullable = false, length = 200)
    private String facilityName;

    @Column(name = "facility_type", nullable = false, length = 40)
    private String facilityType;

    @Column(name = "country_code", nullable = false, length = 8)
    private String countryCode;

    @Column(name = "public_city", nullable = false, length = 120)
    private String publicCity;

    @Column(name = "exact_address", nullable = false, length = 400)
    private String exactAddress;

    @Column(name = "worker_count", nullable = false)
    private Integer workerCount;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected FacilityEntity() {
    }

    public FacilityEntity(
            UUID id,
            UUID partyId,
            String facilityCode,
            String facilityName,
            String facilityType,
            String countryCode,
            String publicCity,
            String exactAddress,
            Integer workerCount
    ) {
        this.id = id;
        this.partyId = partyId;
        this.facilityCode = facilityCode;
        this.facilityName = facilityName;
        this.facilityType = facilityType;
        this.countryCode = countryCode;
        this.publicCity = publicCity;
        this.exactAddress = exactAddress;
        this.workerCount = workerCount;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getPartyId() { return partyId; }
    public String getFacilityCode() { return facilityCode; }
    public String getFacilityName() { return facilityName; }
    public String getFacilityType() { return facilityType; }
    public String getCountryCode() { return countryCode; }
    public String getPublicCity() { return publicCity; }
    public String getExactAddress() { return exactAddress; }
    public Integer getWorkerCount() { return workerCount; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
