package com.threadtrace.party.api;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.party.domain.FacilityEntity;
import com.threadtrace.party.domain.PartyEntity;
import com.threadtrace.party.domain.PartyType;
import com.threadtrace.party.domain.ProductionLineEntity;
import com.threadtrace.party.repository.FacilityRepository;
import com.threadtrace.party.repository.PartyRepository;
import com.threadtrace.party.repository.ProductionLineRepository;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Requirement FR1: Register suppliers (spinning/fabric mills, dye houses, wash plants,
 * trims suppliers), factories, and production lines with identifiers and locations.
 */
@Service
public class PartyRegistrationService {

    private final PartyRepository partyRepository;
    private final FacilityRepository facilityRepository;
    private final ProductionLineRepository productionLineRepository;

    public PartyRegistrationService(
            PartyRepository partyRepository,
            FacilityRepository facilityRepository,
            ProductionLineRepository productionLineRepository
    ) {
        this.partyRepository = partyRepository;
        this.facilityRepository = facilityRepository;
        this.productionLineRepository = productionLineRepository;
    }

    public record CreatePartyCommand(
            @NotBlank String partyCode,
            @NotBlank String name,
            @NotNull PartyType partyType,
            @NotBlank String countryCode,
            @NotBlank String publicRegion,
            String brandTenantId,
            @DecimalMin("0.0") BigDecimal unitPriceUsd,
            @NotBlank String exactAddress,
            @Min(1) Integer workerCount
    ) {}

    public record CreateFacilityCommand(
            @NotNull UUID partyId,
            @NotBlank String facilityCode,
            @NotBlank String facilityName,
            @NotBlank String facilityType,
            @NotBlank String countryCode,
            @NotBlank String publicCity,
            @NotBlank String exactAddress,
            @Min(1) Integer workerCount
    ) {}

    public record CreateProductionLineCommand(
            @NotNull UUID facilityId,
            @NotBlank String lineCode,
            @NotBlank String processType,
            @Min(1) Integer dailyCapacityPieces
    ) {}

    public record PublicPartySummaryDto(
            UUID id,
            String partyCode,
            String name,
            PartyType partyType,
            String countryCode,
            String publicRegion
    ) {}

    public record AuditorPartyDetailDto(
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
    ) {}

    @Transactional
    public PartyEntity registerParty(CreatePartyCommand cmd) {
        partyRepository.findByPartyCode(cmd.partyCode()).ifPresent(existing -> {
            throw new DomainRuleViolationException(
                    "DUPLICATE_PARTY_CODE",
                    "Party with code '" + cmd.partyCode() + "' already exists.");
        });
        PartyEntity entity = new PartyEntity(
                UUID.randomUUID(),
                cmd.partyCode(),
                cmd.name(),
                cmd.partyType(),
                cmd.countryCode(),
                cmd.publicRegion(),
                cmd.brandTenantId(),
                cmd.unitPriceUsd(),
                cmd.exactAddress(),
                cmd.workerCount()
        );
        return partyRepository.save(entity);
    }

    @Transactional
    public FacilityEntity registerFacility(CreateFacilityCommand cmd) {
        if (!partyRepository.existsById(cmd.partyId())) {
            throw new ResourceNotFoundException("Party not found: " + cmd.partyId());
        }
        facilityRepository.findByFacilityCode(cmd.facilityCode()).ifPresent(existing -> {
            throw new DomainRuleViolationException(
                    "DUPLICATE_FACILITY_CODE",
                    "Facility with code '" + cmd.facilityCode() + "' already exists.");
        });
        FacilityEntity facility = new FacilityEntity(
                UUID.randomUUID(),
                cmd.partyId(),
                cmd.facilityCode(),
                cmd.facilityName(),
                cmd.facilityType(),
                cmd.countryCode(),
                cmd.publicCity(),
                cmd.exactAddress(),
                cmd.workerCount()
        );
        return facilityRepository.save(facility);
    }

    @Transactional
    public ProductionLineEntity registerProductionLine(CreateProductionLineCommand cmd) {
        if (!facilityRepository.existsById(cmd.facilityId())) {
            throw new ResourceNotFoundException("Facility not found: " + cmd.facilityId());
        }
        productionLineRepository.findByLineCode(cmd.lineCode()).ifPresent(existing -> {
            throw new DomainRuleViolationException(
                    "DUPLICATE_LINE_CODE",
                    "Production line with code '" + cmd.lineCode() + "' already exists.");
        });
        ProductionLineEntity line = new ProductionLineEntity(
                UUID.randomUUID(),
                cmd.facilityId(),
                cmd.lineCode(),
                cmd.processType(),
                cmd.dailyCapacityPieces()
        );
        return productionLineRepository.save(line);
    }

    @Transactional(readOnly = true)
    public Page<PublicPartySummaryDto> listPublicParties(Pageable pageable) {
        return partyRepository.findAll(pageable).map(p -> new PublicPartySummaryDto(
                p.getId(),
                p.getPartyCode(),
                p.getName(),
                p.getPartyType(),
                p.getCountryCode(),
                p.getPublicRegion()
        ));
    }

    @Transactional(readOnly = true)
    public Page<FacilityEntity> listFacilities(Pageable pageable) {
        return facilityRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Page<ProductionLineEntity> listProductionLines(UUID facilityId, Pageable pageable) {
        if (facilityId != null) {
            return productionLineRepository.findByFacilityId(facilityId, pageable);
        }
        return productionLineRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public FacilityEntity getFacilityOrThrow(UUID facilityId) {
        return facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found: " + facilityId));
    }

    @Transactional(readOnly = true)
    public PartyEntity getPartyOrThrow(UUID partyId) {
        return partyRepository.findById(partyId)
                .orElseThrow(() -> new ResourceNotFoundException("Party not found: " + partyId));
    }
}
