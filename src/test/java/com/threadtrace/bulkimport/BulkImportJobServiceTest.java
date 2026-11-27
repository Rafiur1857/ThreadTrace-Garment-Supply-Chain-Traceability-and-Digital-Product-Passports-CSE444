package com.threadtrace.bulkimport;

import com.threadtrace.bulkimport.adapter.CsvCuttingReportAdapter;
import com.threadtrace.bulkimport.adapter.ExcelPackingListAdapter;
import com.threadtrace.bulkimport.api.BulkImportJobService;
import com.threadtrace.bulkimport.api.BulkImportJobService.BulkImportReport;
import com.threadtrace.lineage.api.LotEventCommandService;
import com.threadtrace.lineage.api.LotEventCommandService.MassBalanceCheckResult;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.repository.LotRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BulkImportJobServiceTest {

    @Mock
    private LotEventCommandService lotEventCommandService;

    @Mock
    private LotRepository lotRepository;

    private BulkImportJobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new BulkImportJobService(
                List.of(new CsvCuttingReportAdapter(), new ExcelPackingListAdapter()),
                lotEventCommandService,
                lotRepository
        );
    }

    @Test
    @DisplayName("FR9: CSV bulk import accepts valid RECEIVE & CUT rows and reports exact row-level rejections")
    void csvImportReportsAcceptedAndRejectedRows() {
        UUID facId = UUID.randomUUID();
        UUID existingLotId = UUID.randomUUID();
        LotEntity existing = new LotEntity(
                existingLotId, "LOT-EXIST-2", "ST-1", "NORDIC-BRAND", facId,
                "Denim", "100% Cotton", LotStatus.RECEIVED, new BigDecimal("100.0"), UnitOfMeasure.KG,
                new BigDecimal("100.0"), 0, new BigDecimal("100.0"), BigDecimal.ZERO,
                new BigDecimal("100.0"), BigDecimal.ZERO, false, null, "e".repeat(64)
        );

        String csv = String.join("\n",
                "lotNumber,styleCode,brandTenantId,facilityId,eventType,processStep,materialDescription,fiberComposition,inputMassKg,outputMassKg,unit,outputPieces,claimedOrganicPct,claimedRecycledPct,waterLiters,energyKwh",
                "LOT-NEW-1,ST-1,NORDIC-BRAND," + facId + ",RECEIVE,RECEIVE,Cotton,100% Cotton,100.0,100.0,KG,0,100.0,0.0,10.0,5.0",
                "LOT-EXIST-2,ST-1,NORDIC-BRAND," + facId + ",CUT,CUT,Cotton,100% Cotton,100.0,92.0,KG,360,100.0,0.0,0.0,12.0",
                "LOT-LOSS-3,ST-1,NORDIC-BRAND," + facId + ",CUT,CUT,Cotton,100% Cotton,100.0,70.0,KG,200,100.0,0.0,0.0,12.0",
                "LOT-ORPHAN-4,ST-1,NORDIC-BRAND," + facId + ",CUT,CUT,Cotton,100% Cotton,100.0,95.0,KG,300,100.0,0.0,0.0,12.0"
        );

        when(lotEventCommandService.evaluateMassBalance(eq("RECEIVE"), any(), any()))
                .thenReturn(new MassBalanceCheckResult(false, null));
        when(lotEventCommandService.evaluateMassBalance(eq("CUT"), eq(new BigDecimal("100.0")), eq(new BigDecimal("92.0"))))
                .thenReturn(new MassBalanceCheckResult(false, null));
        when(lotEventCommandService.evaluateMassBalance(eq("CUT"), eq(new BigDecimal("100.0")), eq(new BigDecimal("70.0"))))
                .thenReturn(new MassBalanceCheckResult(true, "Process loss violation at CUT: actual loss 30.00% exceeds 12.00%"));
        when(lotEventCommandService.evaluateMassBalance(eq("CUT"), eq(new BigDecimal("100.0")), eq(new BigDecimal("95.0"))))
                .thenReturn(new MassBalanceCheckResult(false, null));

        when(lotRepository.findByLotNumber("LOT-NEW-1")).thenReturn(Optional.empty());
        when(lotRepository.findByLotNumber("LOT-EXIST-2")).thenReturn(Optional.of(existing));
        when(lotRepository.findByLotNumber("LOT-ORPHAN-4")).thenReturn(Optional.empty());

        BulkImportReport report = jobService.executeBulkImport(
                "CSV", new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertEquals("CSV", report.formatUsed());
        assertEquals(4, report.totalRowsRead());
        assertEquals(2, report.acceptedCount());
        assertEquals(2, report.rejectedCount());
        assertTrue(report.rejectedRows().stream().anyMatch(r ->
                r.lotNumber().equals("LOT-LOSS-3") && r.rejectionReason().contains("30.00%")));
        assertTrue(report.rejectedRows().stream().anyMatch(r ->
                r.lotNumber().equals("LOT-ORPHAN-4") && r.rejectionReason().contains("Orphan event rejected")));
        verify(lotEventCommandService).receiveLot(any());
        verify(lotEventCommandService).recordStepEvent(any());
    }

    @Test
    @DisplayName("FR9: Excel (.xlsx) Adapter imports rows via Apache POI and unsupported format is rejected")
    void excelImportViaAdapterAndUnsupportedFormatRejected() throws Exception {
        UUID facId = UUID.randomUUID();
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("PackingList");
            Row header = sheet.createRow(0);
            String[] cols = {"lotNumber", "styleCode", "brandTenantId", "facilityId", "eventType", "processStep",
                    "materialDescription", "fiberComposition", "inputMassKg", "outputMassKg", "unit",
                    "outputPieces", "claimedOrganicPct", "claimedRecycledPct", "waterLiters", "energyKwh"};
            for (int i = 0; i < cols.length; i++) header.createCell(i).setCellValue(cols[i]);
            Row data = sheet.createRow(1);
            String[] vals = {"LOT-XLSX-1", "ST-99", "NORDIC-BRAND", facId.toString(), "RECEIVE", "RECEIVE",
                    "Organic Jersey", "100% Cotton", "80.0", "80.0", "KG", "320", "100.0", "0.0", "15.0", "8.0"};
            for (int i = 0; i < vals.length; i++) data.createCell(i).setCellValue(vals[i]);
            wb.write(out);
            xlsxBytes = out.toByteArray();
        }

        when(lotEventCommandService.evaluateMassBalance(eq("RECEIVE"), any(), any()))
                .thenReturn(new MassBalanceCheckResult(false, null));
        when(lotRepository.findByLotNumber("LOT-XLSX-1")).thenReturn(Optional.empty());

        BulkImportReport report = jobService.executeBulkImport("XLSX", new ByteArrayInputStream(xlsxBytes));
        assertEquals("XLSX", report.formatUsed());
        assertEquals(1, report.acceptedCount());
        assertEquals(0, report.rejectedCount());

        assertThrows(IllegalArgumentException.class,
                () -> jobService.executeBulkImport("XML", new ByteArrayInputStream(new byte[0])));
    }
}
