package com.threadtrace.lineage.trace;

import com.threadtrace.lineage.trace.RecursiveLineageQueryDao.TraceResultDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trace")
@Tag(name = "FR3 & QA1: Backward & Forward Supply-Chain Traceability")
public class TraceabilityController {

    private final RecursiveLineageQueryDao lineageQueryDao;

    public TraceabilityController(RecursiveLineageQueryDao lineageQueryDao) {
        this.lineageQueryDao = lineageQueryDao;
    }

    @GetMapping("/backward/{lotId}")
    @Operation(summary = "Trace a carton or garment lot backward to all upstream source lots and mills (FR3, QA1)")
    public TraceResultDto traceBackward(@PathVariable UUID lotId) {
        return lineageQueryDao.traceBackward(lotId);
    }

    @GetMapping("/forward/{lotId}")
    @Operation(summary = "Trace a fabric or yarn lot forward to every downstream bundle, carton, and shipment (FR3, QA1)")
    public TraceResultDto traceForward(@PathVariable UUID lotId) {
        return lineageQueryDao.traceForward(lotId);
    }
}
