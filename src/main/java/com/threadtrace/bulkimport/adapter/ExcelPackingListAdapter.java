package com.threadtrace.bulkimport.adapter;

import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * GoF Design Pattern #5: Adapter Pattern — Concrete Adapter #2 (Excel .xlsx Packing Lists).
 */
@Component
public class ExcelPackingListAdapter implements FactoryImportRowAdapter {

    @Override
    public String getSupportedFormat() {
        return "XLSX";
    }

    @Override
    public List<CanonicalLotImportRow> parseRows(InputStream inputStream) {
        List<CanonicalLotImportRow> result = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String lotNumber = formatter.formatCellValue(row.getCell(0)).trim();
                if (lotNumber.isEmpty()) {
                    continue;
                }
                result.add(new CanonicalLotImportRow(
                        r + 1,
                        lotNumber,
                        formatter.formatCellValue(row.getCell(1)).trim(),
                        formatter.formatCellValue(row.getCell(2)).trim(),
                        UUID.fromString(formatter.formatCellValue(row.getCell(3)).trim()),
                        LotEventType.valueOf(formatter.formatCellValue(row.getCell(4)).trim().toUpperCase()),
                        formatter.formatCellValue(row.getCell(5)).trim().toUpperCase(),
                        formatter.formatCellValue(row.getCell(6)).trim(),
                        formatter.formatCellValue(row.getCell(7)).trim(),
                        new BigDecimal(formatter.formatCellValue(row.getCell(8)).trim()),
                        new BigDecimal(formatter.formatCellValue(row.getCell(9)).trim()),
                        UnitOfMeasure.valueOf(formatter.formatCellValue(row.getCell(10)).trim().toUpperCase()),
                        Integer.parseInt(formatter.formatCellValue(row.getCell(11)).trim()),
                        new BigDecimal(formatter.formatCellValue(row.getCell(12)).trim()),
                        new BigDecimal(formatter.formatCellValue(row.getCell(13)).trim()),
                        new BigDecimal(formatter.formatCellValue(row.getCell(14)).trim()),
                        new BigDecimal(formatter.formatCellValue(row.getCell(15)).trim())
                ));
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse Excel (.xlsx) factory import: " + e.getMessage(), e);
        }
        return result;
    }
}
