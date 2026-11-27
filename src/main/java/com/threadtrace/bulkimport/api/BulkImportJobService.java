package com.threadtrace.bulkimport.api;

import com.threadtrace.bulkimport.adapter.CanonicalLotImportRow;
import com.threadtrace.bulkimport.adapter.FactoryImportRowAdapter;
import com.threadtrace.lineage.api.LotEventCommandService;
import com.threadtrace.lineage.api.LotEventCommandService.MassBalanceCheckResult;
import com.threadtrace.lineage.api.LotEventCommandService.ReceiveLotCommand;
import com.threadtrace.lineage.api.LotEventCommandService.RecordLotStepCommand;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.repository.LotRepository;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Requirement FR9: Bulk import of daily CSV or Excel exports from factory systems
 * with validation; rejected rows are reported with exact row numbers and reasons.
 */
@Service
public class BulkImportJobService {

    public record RejectedImportRow(int rowNumber, String lotNumber, String rejectionReason) {}

    public record BulkImportReport(
            String formatUsed,
            int totalRowsRead,
            int acceptedCount,
            int rejectedCount,
            List<RejectedImportRow> rejectedRows
    ) {}

    private final Map<String, FactoryImportRowAdapter> adapters = new HashMap<>();
    private final LotEventCommandService lotEventCommandService;
    private final LotRepository lotRepository;

    public BulkImportJobService(
            List<FactoryImportRowAdapter> adapterBeans,
            LotEventCommandService lotEventCommandService,
            LotRepository lotRepository
    ) {
        for (FactoryImportRowAdapter adapter : adapterBeans) {
            adapters.put(adapter.getSupportedFormat().toUpperCase(), adapter);
        }
        this.lotEventCommandService = lotEventCommandService;
        this.lotRepository = lotRepository;
    }

    public BulkImportReport executeBulkImport(String format, InputStream inputStream) {
        FactoryImportRowAdapter adapter = adapters.get(format.toUpperCase());
        if (adapter == null) {
            throw new IllegalArgumentException("Unsupported bulk import format: " + format);
        }

        List<CanonicalLotImportRow> rows = adapter.parseRows(inputStream);
        int accepted = 0;
        List<RejectedImportRow> rejected = new ArrayList<>();

        for (CanonicalLotImportRow row : rows) {
            try {
                validateAndProcessRow(row);
                accepted++;
            } catch (Exception ex) {
                rejected.add(new RejectedImportRow(row.rowNumber(), row.lotNumber(), ex.getMessage()));
            }
        }

        return new BulkImportReport(
                adapter.getSupportedFormat(),
                rows.size(),
                accepted,
                rejected.size(),
                rejected
        );
    }

    private void validateAndProcessRow(CanonicalLotImportRow row) {
        if (row.lotNumber() == null || row.lotNumber().isBlank()) {
            throw new IllegalArgumentException("Missing lotNumber");
        }
        if (row.inputMassKg().compareTo(BigDecimal.ZERO) <= 0 || row.outputMassKg().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Input and output mass must be strictly positive");
        }

        MassBalanceCheckResult massCheck = lotEventCommandService.evaluateMassBalance(
                row.processStep(), row.inputMassKg(), row.outputMassKg());
        if (massCheck.violated()) {
            throw new IllegalArgumentException(massCheck.reason());
        }

        Optional<LotEntity> existingLot = lotRepository.findByLotNumber(row.lotNumber());
        if (existingLot.isEmpty()) {
            if (row.eventType() != LotEventType.RECEIVE) {
                throw new IllegalArgumentException(
                        "Orphan event rejected: lot '" + row.lotNumber() + "' has not been received yet.");
            }
            lotEventCommandService.receiveLot(new ReceiveLotCommand(
                    row.lotNumber(),
                    row.styleCode(),
                    row.brandTenantId(),
                    row.facilityId(),
                    row.materialDescription(),
                    row.fiberComposition(),
                    row.outputMassKg(),
                    row.unitOfMeasure(),
                    row.outputMassKg(),
                    row.outputPieces(),
                    row.claimedOrganicPct(),
                    row.claimedRecycledPct(),
                    row.waterLiters(),
                    row.energyKwh(),
                    "Imported via Bulk Import (" + row.processStep() + ")"
            ));
        } else {
            lotEventCommandService.recordStepEvent(new RecordLotStepCommand(
                    existingLot.get().getId(),
                    row.eventType(),
                    row.processStep(),
                    row.facilityId(),
                    null,
                    row.inputMassKg(),
                    row.outputMassKg(),
                    row.unitOfMeasure(),
                    row.inputMassKg(),
                    row.outputMassKg(),
                    row.outputPieces(),
                    row.waterLiters(),
                    row.energyKwh(),
                    "Imported via Bulk Import (" + row.processStep() + ")"
            ));
        }
    }
}
