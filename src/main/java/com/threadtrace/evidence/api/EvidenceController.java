package com.threadtrace.evidence.api;

import com.threadtrace.evidence.api.EvidenceService.RegisterEvidenceCommand;
import com.threadtrace.evidence.domain.EvidenceDocumentEntity;
import com.threadtrace.evidence.domain.LotEvidenceLinkEntity;
import com.threadtrace.evidence.event.ExpiryAlertNotificationListener;
import com.threadtrace.evidence.event.ExpiryAlertNotificationListener.ExpiryAlertRecord;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/evidence")
@Tag(name = "FR5: Certificates, Test Reports & Expiry Observer Alerts")
public class EvidenceController {

    private final EvidenceService evidenceService;
    private final ExpiryAlertNotificationListener alertListener;

    public EvidenceController(
            EvidenceService evidenceService,
            ExpiryAlertNotificationListener alertListener
    ) {
        this.evidenceService = evidenceService;
        this.alertListener = alertListener;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload and register a sustainability certificate or lab test report (FR5)")
    public EvidenceDocumentEntity registerEvidence(@Valid @RequestBody RegisterEvidenceCommand command) {
        return evidenceService.registerEvidence(command);
    }

    @PostMapping("/{evidenceId}/attach/{lotId}")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Attach an evidence certificate to a production lot (FR5)")
    public LotEvidenceLinkEntity attachToLot(@PathVariable UUID evidenceId, @PathVariable UUID lotId) {
        return evidenceService.attachEvidenceToLot(lotId, evidenceId);
    }

    @PostMapping("/scan-expiry")
    @Operation(summary = "Trigger Observer scan for certificates expiring within 30 days or already expired (FR5)")
    public Map<String, Object> scanExpiry(@RequestParam(required = false) LocalDate referenceDate) {
        LocalDate targetDate = referenceDate != null ? referenceDate : LocalDate.now();
        int count = evidenceService.scanAndPublishExpiryEvents(targetDate);
        return Map.of("referenceDate", targetDate.toString(), "eventsPublished", count);
    }

    @GetMapping("/alerts")
    @Operation(summary = "List 30-day expiry warnings and expired certificate alerts (FR5)")
    public List<ExpiryAlertRecord> listAlerts() {
        return alertListener.getActiveAlerts();
    }

    @GetMapping
    @Operation(summary = "Paginated list of registered certificates and test reports (C3)")
    public Page<EvidenceDocumentEntity> listEvidence(@PageableDefault(size = 20) Pageable pageable) {
        return evidenceService.listEvidence(pageable);
    }
}
