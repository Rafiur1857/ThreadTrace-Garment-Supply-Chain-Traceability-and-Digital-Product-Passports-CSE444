package com.threadtrace.lineage.api;

import com.threadtrace.lineage.api.LotEventCommandService.MergeLotsCommand;
import com.threadtrace.lineage.api.LotEventCommandService.ReceiveLotCommand;
import com.threadtrace.lineage.api.LotEventCommandService.RecordLotStepCommand;
import com.threadtrace.lineage.api.LotEventCommandService.SplitLotCommand;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventEntity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lots")
@Tag(name = "FR2 & FR4: Production Lots, Splits, Merges & Immutable Events")
public class LotEventController {

    private final LotEventCommandService lotEventCommandService;

    public LotEventController(LotEventCommandService lotEventCommandService) {
        this.lotEventCommandService = lotEventCommandService;
    }

    @PostMapping("/receive")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Receive an initial raw yarn, fabric, or trim lot into a facility (FR2)")
    public LotEntity receiveLot(@Valid @RequestBody ReceiveLotCommand command) {
        return lotEventCommandService.receiveLot(command);
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record an immutable transformation event (CUT, SEW, WASH_DYE, FINISH, PACK, SHIP, CORRECTION) on a lot (FR2, FR4)")
    public LotEventEntity recordStepEvent(@Valid @RequestBody RecordLotStepCommand command) {
        return lotEventCommandService.recordStepEvent(command);
    }

    @PostMapping("/split")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Split one parent lot into multiple child lots with mass-balance verification (FR2, FR4)")
    public List<LotEntity> splitLot(@Valid @RequestBody SplitLotCommand command) {
        return lotEventCommandService.splitLot(command);
    }

    @PostMapping("/merge")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Merge multiple parent lots into a single child lot with certified claim cap verification (FR2, FR4)")
    public LotEntity mergeLots(@Valid @RequestBody MergeLotsCommand command) {
        return lotEventCommandService.mergeLots(command);
    }

    @GetMapping
    @Operation(summary = "Paginated list of production lots (C3)")
    public Page<LotEntity> listLots(@PageableDefault(size = 20) Pageable pageable) {
        return lotEventCommandService.listLots(pageable);
    }

    @GetMapping("/{lotId}/events")
    @Operation(summary = "Paginated list of immutable events for a specific lot (FR2, C3)")
    public Page<LotEventEntity> listLotEvents(
            @PathVariable UUID lotId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return lotEventCommandService.listEventsForLot(lotId, pageable);
    }
}
