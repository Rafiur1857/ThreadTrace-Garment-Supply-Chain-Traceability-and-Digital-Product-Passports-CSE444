package com.threadtrace.bulkimport.adapter;

import com.opencsv.CSVReader;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * GoF Design Pattern #5: Adapter Pattern — Concrete Adapter #1 (CSV Cutting Reports).
 * Expected CSV columns:
 * lotNumber,styleCode,brandTenantId,facilityId,eventType,processStep,materialDescription,fiberComposition,inputMassKg,outputMassKg,unit,outputPieces,claimedOrganicPct,claimedRecycledPct,waterLiters,energyKwh
 */
@Component
public class CsvCuttingReportAdapter implements FactoryImportRowAdapter {

    @Override
    public String getSupportedFormat() {
        return "CSV";
    }

    @Override
    public List<CanonicalLotImportRow> parseRows(InputStream inputStream) {
        List<CanonicalLotImportRow> result = new ArrayList<>();
        try (CSVReader reader = new CSVReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            List<String[]> allRows = reader.readAll();
            for (int i = 1; i < allRows.size(); i++) {
                String[] cols = allRows.get(i);
                if (cols.length < 16) {
                    continue;
                }
                result.add(new CanonicalLotImportRow(
                        i + 1,
                        cols[0].trim(),
                        cols[1].trim(),
                        cols[2].trim(),
                        UUID.fromString(cols[3].trim()),
                        LotEventType.valueOf(cols[4].trim().toUpperCase()),
                        cols[5].trim().toUpperCase(),
                        cols[6].trim(),
                        cols[7].trim(),
                        new BigDecimal(cols[8].trim()),
                        new BigDecimal(cols[9].trim()),
                        UnitOfMeasure.valueOf(cols[10].trim().toUpperCase()),
                        Integer.parseInt(cols[11].trim()),
                        new BigDecimal(cols[12].trim()),
                        new BigDecimal(cols[13].trim()),
                        new BigDecimal(cols[14].trim()),
                        new BigDecimal(cols[15].trim())
                ));
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse CSV factory import: " + e.getMessage(), e);
        }
        return result;
    }
}
