package com.threadtrace.bulkimport.api;

import com.threadtrace.bulkimport.api.BulkImportJobService.BulkImportReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/bulk-import")
@Tag(name = "FR9: Factory CSV & Excel Bulk Import")
public class BulkImportController {

    private final BulkImportJobService bulkImportJobService;

    public BulkImportController(BulkImportJobService bulkImportJobService) {
        this.bulkImportJobService = bulkImportJobService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a daily CSV or Excel (.xlsx) factory report and receive row validation results (FR9)")
    public BulkImportReport uploadFactoryFile(
            @RequestParam("format") String format,
            @RequestParam("file") MultipartFile file
    ) throws Exception {
        return bulkImportJobService.executeBulkImport(format, file.getInputStream());
    }

    @PostMapping(value = "/csv-text", consumes = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Import raw CSV text payload directly for automated testing (FR9)")
    public BulkImportReport importCsvText(@RequestBody String csvContent) {
        return bulkImportJobService.executeBulkImport(
                "CSV", new ByteArrayInputStream(csvContent.getBytes(StandardCharsets.UTF_8)));
    }
}
