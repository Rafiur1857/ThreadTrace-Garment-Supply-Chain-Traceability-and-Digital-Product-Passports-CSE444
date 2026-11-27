package com.threadtrace.party.api;

import com.threadtrace.party.api.PartyRegistrationService.CreateFacilityCommand;
import com.threadtrace.party.api.PartyRegistrationService.CreatePartyCommand;
import com.threadtrace.party.api.PartyRegistrationService.CreateProductionLineCommand;
import com.threadtrace.party.api.PartyRegistrationService.PublicPartySummaryDto;
import com.threadtrace.party.domain.FacilityEntity;
import com.threadtrace.party.domain.PartyEntity;
import com.threadtrace.party.domain.ProductionLineEntity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "FR1: Parties, Facilities & Production Lines")
public class PartyController {

    private final PartyRegistrationService partyService;

    public PartyController(PartyRegistrationService partyService) {
        this.partyService = partyService;
    }

    @PostMapping("/parties")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a supplier, mill, wash plant, or garment factory (FR1)")
    public PartyEntity registerParty(@Valid @RequestBody CreatePartyCommand command) {
        return partyService.registerParty(command);
    }

    @GetMapping("/parties")
    @Operation(summary = "Paginated list of registered supply-chain parties (Public safe summary, C3)")
    public Page<PublicPartySummaryDto> listParties(@PageableDefault(size = 20) Pageable pageable) {
        return partyService.listPublicParties(pageable);
    }

    @PostMapping("/facilities")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a manufacturing facility under a party (FR1)")
    public FacilityEntity registerFacility(@Valid @RequestBody CreateFacilityCommand command) {
        return partyService.registerFacility(command);
    }

    @GetMapping("/facilities")
    @Operation(summary = "Paginated list of manufacturing facilities (C3)")
    public Page<FacilityEntity> listFacilities(@PageableDefault(size = 20) Pageable pageable) {
        return partyService.listFacilities(pageable);
    }

    @PostMapping("/production-lines")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a production line inside a facility (FR1)")
    public ProductionLineEntity registerProductionLine(@Valid @RequestBody CreateProductionLineCommand command) {
        return partyService.registerProductionLine(command);
    }

    @GetMapping("/production-lines")
    @Operation(summary = "Paginated list of production lines (C3)")
    public Page<ProductionLineEntity> listProductionLines(
            @RequestParam(required = false) UUID facilityId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return partyService.listProductionLines(facilityId, pageable);
    }
}
