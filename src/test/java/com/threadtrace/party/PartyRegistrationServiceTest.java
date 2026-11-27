package com.threadtrace.party;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.party.api.PartyRegistrationService;
import com.threadtrace.party.api.PartyRegistrationService.CreateFacilityCommand;
import com.threadtrace.party.api.PartyRegistrationService.CreatePartyCommand;
import com.threadtrace.party.api.PartyRegistrationService.CreateProductionLineCommand;
import com.threadtrace.party.api.PartyRegistrationService.PublicPartySummaryDto;
import com.threadtrace.party.domain.FacilityEntity;
import com.threadtrace.party.domain.PartyEntity;
import com.threadtrace.party.domain.PartyType;
import com.threadtrace.party.domain.ProductionLineEntity;
import com.threadtrace.party.repository.FacilityRepository;
import com.threadtrace.party.repository.PartyRepository;
import com.threadtrace.party.repository.ProductionLineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartyRegistrationServiceTest {

    @Mock
    private PartyRepository partyRepository;

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private ProductionLineRepository productionLineRepository;

    private PartyRegistrationService service;

    @BeforeEach
    void setUp() {
        service = new PartyRegistrationService(partyRepository, facilityRepository, productionLineRepository);
    }

    @Test
    @DisplayName("FR1: Registers party, rejects duplicate party code, and maps public summaries")
    void registerPartyAndPublicListing() {
        CreatePartyCommand cmd = new CreatePartyCommand(
                "MILL-BD-01", "Bengal Spinning Mill", PartyType.SPINNING_MILL,
                "BD", "Gazipur", "NORDIC-BRAND", new BigDecimal("4.25"),
                "Plot 12, Kashimpur Industrial Park", 850
        );
        when(partyRepository.findByPartyCode("MILL-BD-01")).thenReturn(Optional.empty());
        when(partyRepository.save(any(PartyEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        PartyEntity saved = service.registerParty(cmd);
        assertNotNull(saved.getId());
        assertEquals("MILL-BD-01", saved.getPartyCode());
        assertEquals(PartyType.SPINNING_MILL, saved.getPartyType());
        verify(partyRepository).save(any(PartyEntity.class));

        // Duplicate party code rejected
        when(partyRepository.findByPartyCode("MILL-BD-01")).thenReturn(Optional.of(saved));
        DomainRuleViolationException dup = assertThrows(
                DomainRuleViolationException.class, () -> service.registerParty(cmd));
        assertEquals("DUPLICATE_PARTY_CODE", dup.getRuleCode());

        // Public listing projects to PublicPartySummaryDto
        when(partyRepository.findAll(PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(saved)));
        Page<PublicPartySummaryDto> publicPage = service.listPublicParties(PageRequest.of(0, 10));
        assertEquals(1, publicPage.getTotalElements());
        assertEquals("Gazipur", publicPage.getContent().get(0).publicRegion());
    }

    @Test
    @DisplayName("FR1: Registers facility & production line and enforces parent existence & code uniqueness")
    void registerFacilityAndProductionLine() {
        UUID partyId = UUID.randomUUID();
        CreateFacilityCommand facCmd = new CreateFacilityCommand(
                partyId, "FAC-SAVAR-01", "Savar Garment Plant", "CUT_SEW",
                "BD", "Dhaka", "Plot 45, DEPZ Savar", 1450
        );

        // Missing party -> 404
        when(partyRepository.existsById(partyId)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.registerFacility(facCmd));

        // Valid party -> saves facility
        when(partyRepository.existsById(partyId)).thenReturn(true);
        when(facilityRepository.findByFacilityCode("FAC-SAVAR-01")).thenReturn(Optional.empty());
        when(facilityRepository.save(any(FacilityEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        FacilityEntity savedFac = service.registerFacility(facCmd);
        assertEquals("FAC-SAVAR-01", savedFac.getFacilityCode());

        // Duplicate facility code -> violation
        when(facilityRepository.findByFacilityCode("FAC-SAVAR-01")).thenReturn(Optional.of(savedFac));
        assertThrows(DomainRuleViolationException.class, () -> service.registerFacility(facCmd));

        // Production line registration
        UUID facId = savedFac.getId();
        CreateProductionLineCommand lineCmd = new CreateProductionLineCommand(facId, "LINE-SEW-A", "SEW", 1200);
        when(facilityRepository.existsById(facId)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.registerProductionLine(lineCmd));

        when(facilityRepository.existsById(facId)).thenReturn(true);
        when(productionLineRepository.findByLineCode("LINE-SEW-A")).thenReturn(Optional.empty());
        when(productionLineRepository.save(any(ProductionLineEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        ProductionLineEntity savedLine = service.registerProductionLine(lineCmd);
        assertEquals("LINE-SEW-A", savedLine.getLineCode());
        assertEquals(1200, savedLine.getDailyCapacityPieces());
    }
}
