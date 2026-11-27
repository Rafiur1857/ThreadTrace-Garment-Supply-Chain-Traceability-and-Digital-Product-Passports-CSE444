package com.threadtrace.ui.api;

import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.audience.proxy.PassportViewService;
import com.threadtrace.audience.proxy.PassportViewService.PassportEnvelope;
import com.threadtrace.bulkimport.api.BulkImportJobService;
import com.threadtrace.bulkimport.api.BulkImportJobService.BulkImportReport;
import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.evidence.api.EvidenceService;
import com.threadtrace.evidence.event.ExpiryAlertNotificationListener;
import com.threadtrace.evidence.event.ExpiryAlertNotificationListener.ExpiryAlertRecord;
import com.threadtrace.footprint.strategy.AllocationStrategyRegistry;
import com.threadtrace.footprint.visitor.FootprintRollupVisitor;
import com.threadtrace.footprint.visitor.FootprintSummary;
import com.threadtrace.lineage.composite.LineageNode;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.repository.LotRepository;
import com.threadtrace.lineage.trace.RecursiveLineageQueryDao;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.repository.PassportVersionRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Interactive AJAX action controller for the Enterprise SaaS UI workbenches.
 * Placed strictly in {@code com.threadtrace.ui.api} to honor C6 ArchUnit rule C6-4.
 */
@RestController
public class UiActionController {

    private static final UUID DEFAULT_FACILITY_ID = UUID.fromString("22222222-2222-2222-2222-222222222202");

    private final RecursiveLineageQueryDao lineageQueryDao;
    private final AllocationStrategyRegistry strategyRegistry;
    private final ThreadTraceProperties properties;
    private final EvidenceService evidenceService;
    private final ExpiryAlertNotificationListener alertListener;
    private final PassportViewService passportViewService;
    private final PassportVersionRepository passportVersionRepository;
    private final BulkImportJobService bulkImportJobService;
    private final LotRepository lotRepository;

    public UiActionController(
            RecursiveLineageQueryDao lineageQueryDao,
            AllocationStrategyRegistry strategyRegistry,
            ThreadTraceProperties properties,
            EvidenceService evidenceService,
            ExpiryAlertNotificationListener alertListener,
            PassportViewService passportViewService,
            PassportVersionRepository passportVersionRepository,
            BulkImportJobService bulkImportJobService,
            LotRepository lotRepository
    ) {
        this.lineageQueryDao = lineageQueryDao;
        this.strategyRegistry = strategyRegistry;
        this.properties = properties;
        this.evidenceService = evidenceService;
        this.alertListener = alertListener;
        this.passportViewService = passportViewService;
        this.passportVersionRepository = passportVersionRepository;
        this.bulkImportJobService = bulkImportJobService;
        this.lotRepository = lotRepository;
    }

    @GetMapping({"/ui/api/footprint/{lotId}", "/api/ui/footprint/{lotId}"})
    public Map<String, Object> compareFootprints(@PathVariable UUID lotId) {
        LineageNode tree = lineageQueryDao.buildCompositeLineageTree(lotId);
        FootprintSummary byMass = tree.accept(
                new FootprintRollupVisitor(strategyRegistry.getStrategy("BY_MASS"), properties));
        FootprintSummary byPiece = tree.accept(
                new FootprintRollupVisitor(strategyRegistry.getStrategy("BY_PIECE_COUNT"), properties));
        return Map.of("byMass", byMass, "byPiece", byPiece);
    }

    @PostMapping({"/ui/api/evidence/scan-expiry", "/api/ui/evidence/scan-expiry"})
    public Map<String, Object> triggerExpiryScan() {
        OffsetDateTime scanStarted = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        LocalDate today = LocalDate.now();
        int published = evidenceService.scanAndPublishExpiryEvents(today);
        List<ExpiryAlertRecord> activeAlerts = alertListener.getActiveAlerts();
        List<ExpiryAlertRecord> triggeredAlerts = activeAlerts.stream()
                .filter(a -> a.triggeredAt() != null && !a.triggeredAt().isBefore(scanStarted))
                .toList();
        if (published > 0 && triggeredAlerts.isEmpty()) {
            triggeredAlerts = activeAlerts;
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("referenceDate", today.toString());
        response.put("eventsPublished", published);
        response.put("alerts", triggeredAlerts);
        response.put("activeAlerts", activeAlerts);
        response.put("message", "Observer scan completed: " + published + " expiry/warning event(s) published.");
        return response;
    }

    @GetMapping({"/ui/api/passports/current", "/api/ui/passports/current"})
    public List<Map<String, Object>> listCurrentScopedPassports() {
        UiUserContext user = UiUserContext.current();
        return passportVersionRepository.findByCurrentTrue().stream()
                .filter(p -> !user.isBrand()
                        || (user.brandTenantId() != null && user.brandTenantId().equalsIgnoreCase(p.getBrandTenantId())))
                .sorted(Comparator.comparing(PassportVersionEntity::getPassportUid))
                .map(p -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("passportUid", p.getPassportUid());
                    row.put("versionNumber", p.getVersionNumber());
                    row.put("brandTenantId", p.getBrandTenantId());
                    row.put("styleCode", p.getStyleCode());
                    row.put("publishedReason", p.getPublishedReason());
                    row.put("etagHash", p.getEtagHash());
                    return row;
                })
                .toList();
    }

    @GetMapping({"/ui/api/passports/{passportUid}/preview", "/api/ui/passports/{passportUid}/preview"})
    public Map<String, Object> previewPassportByAudience(
            @PathVariable String passportUid,
            @RequestParam(defaultValue = "PUBLIC") AudienceRole role,
            @RequestParam(required = false) String tenant
    ) {
        UiUserContext user = UiUserContext.current();
        AudienceRole effectiveRole = role;
        String effectiveTenant = tenant;

        // Enforce real session tenant if logged in as a BRAND user trying to escalate or spoof
        if (user.isBrand()) {
            if (role == AudienceRole.AUDITOR) {
                throw new com.threadtrace.common.error.ConfidentialAccessException(
                        "BRAND user '" + user.username() + "' is not authorized to preview AUDITOR confidential fields.");
            }
            if (role == AudienceRole.BRAND) {
                effectiveTenant = user.brandTenantId();
            }
        }

        CallerAudienceContext ctx = new CallerAudienceContext(effectiveRole, effectiveTenant);
        PassportEnvelope env = passportViewService.getCurrentPassport(passportUid, ctx);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requestedRole", effectiveRole.name());
        out.put("requestedTenant", effectiveTenant);
        out.put("etag", env.etagHash());
        out.put("versionNumber", env.versionNumber());
        out.put("passport", env.passport());
        return out;
    }

    @PostMapping({"/ui/api/import/sample-csv", "/api/ui/import/sample-csv"})
    public BulkImportReport runSampleCsvImport() {
        String suffix = String.valueOf(System.currentTimeMillis() % 10000);
        String brand = UiUserContext.current().isBrand() ? UiUserContext.current().brandTenantId() : "NORDIC-BRAND";
        LotEntity existingSample = lotRepository.findByLotNumber("LOT-YARN-101").orElse(null);
        String existingLotNum = existingSample != null ? "LOT-SAMPLE-CUT-" + suffix : "LOT-SAMPLE-A-" + suffix;

        String csv = String.join("\n",
                "lotNumber,styleCode,brandTenantId,facilityId,eventType,processStep,materialDescription,fiberComposition,inputMassKg,outputMassKg,unit,outputPieces,claimedOrganicPct,claimedRecycledPct,waterLiters,energyKwh",
                existingLotNum + ",ST-IMP," + brand + "," + DEFAULT_FACILITY_ID + ",RECEIVE,RECEIVE,Combed Organic Cotton,100% Organic Cotton,100.0,100.0,KG,0,100.0,0.0,15.0,8.0",
                existingLotNum + ",ST-IMP," + brand + "," + DEFAULT_FACILITY_ID + ",CUT,CUT,Combed Organic Cotton,100% Organic Cotton,100.0,91.0,KG,360,100.0,0.0,0.0,10.0",
                "LOT-BAD-LOSS-" + suffix + ",ST-IMP," + brand + "," + DEFAULT_FACILITY_ID + ",CUT,CUT,Denim Roll,100% Cotton,100.0,70.0,KG,200,0.0,0.0,0.0,12.0",
                "LOT-ORPHAN-IMP-" + suffix + ",ST-IMP," + brand + "," + DEFAULT_FACILITY_ID + ",SEW,SEW,Unreceived Panels,100% Cotton,50.0,49.0,KG,180,0.0,0.0,0.0,9.0"
        );
        return bulkImportJobService.executeBulkImport(
                "CSV", new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
    }
}
