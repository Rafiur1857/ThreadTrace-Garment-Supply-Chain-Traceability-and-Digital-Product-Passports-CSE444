package com.threadtrace.passport.api;

import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.audience.proxy.PassportViewService;
import com.threadtrace.audience.proxy.PassportViewService.PassportEnvelope;
import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.qr.QrCodeGeneratorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Controller
@Tag(name = "FR7, FR8 & QA4: Digital Product Passports, QR Codes & Audience Views")
public class PassportController {

    private final PassportPublicationService publicationService;
    private final PassportViewService passportViewService;
    private final QrCodeGeneratorService qrCodeGeneratorService;
    private final ThreadTraceProperties properties;

    public PassportController(
            PassportPublicationService publicationService,
            PassportViewService passportViewService,
            QrCodeGeneratorService qrCodeGeneratorService,
            ThreadTraceProperties properties
    ) {
        this.publicationService = publicationService;
        this.passportViewService = passportViewService;
        this.qrCodeGeneratorService = qrCodeGeneratorService;
        this.properties = properties;
    }

    public record PublishPassportRequest(
            @NotNull UUID shipmentLotId,
            String allocationStrategy,
            Map<String, Object> customFields,
            String reason
    ) {}

    @PostMapping("/api/v1/passports")
    @ResponseBody
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Generate and publish a versioned Digital Product Passport for a shipment lot (FR7)")
    public Map<String, Object> publishPassport(@Valid @RequestBody PublishPassportRequest request) {
        PassportVersionEntity published = publicationService.publishOrUpdatePassport(
                request.shipmentLotId(),
                request.allocationStrategy(),
                request.customFields(),
                request.reason() != null ? request.reason() : "INITIAL_PUBLICATION"
        );
        return Map.of(
                "passportUid", published.getPassportUid(),
                "versionNumber", published.getVersionNumber(),
                "etag", published.getEtagHash(),
                "publicWebUrl", "/passports/" + published.getPassportUid(),
                "publicJsonUrl", "/api/v1/passports/public/" + published.getPassportUid(),
                "qrCodeUrl", "/passports/" + published.getPassportUid() + "/qr.png"
        );
    }

    @GetMapping("/passports/{passportUid}")
    @Operation(summary = "Public HTML Digital Product Passport page with Version Selector, HTTP caching & ETag (FR7, QA4)")
    public String renderPublicPassportPage(
            @PathVariable String passportUid,
            @RequestParam(value = "version", required = false) Integer version,
            WebRequest webRequest,
            Model model
    ) {
        CallerAudienceContext publicCaller = CallerAudienceContext.publicConsumer();
        PassportEnvelope envelope = (version != null)
                ? passportViewService.getPassportVersion(passportUid, version, publicCaller)
                : passportViewService.getCurrentPassport(passportUid, publicCaller);
        if (webRequest.checkNotModified(envelope.etagHash())) {
            return null;
        }
        List<Integer> versions;
        try {
            versions = passportViewService.listVersionNumbers(passportUid, publicCaller);
        } catch (Exception ignored) {
            versions = List.of(envelope.versionNumber());
        }
        model.addAttribute("passport", envelope.passport());
        model.addAttribute("etag", envelope.etagHash());
        model.addAttribute("availableVersions", versions);
        return "passport-public";
    }

    @GetMapping(value = "/passports/{passportUid}/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    @Operation(summary = "Generate QR code PNG pointing to the Digital Product Passport (FR7)")
    public ResponseEntity<byte[]> getPassportQrCode(@PathVariable String passportUid) {
        String targetUrl = resolvePassportPublicUrl(passportUid);
        byte[] png = qrCodeGeneratorService.generatePngQrCode(targetUrl, 256, 256);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(24, TimeUnit.HOURS).cachePublic())
                .varyBy(HttpHeaders.HOST, "X-Forwarded-Host", "X-Forwarded-Proto")
                .body(png);
    }

    private String resolvePassportPublicUrl(String passportUid) {
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/passports/{uid}")
                    .buildAndExpand(passportUid)
                    .toUriString();
        } catch (IllegalStateException ex) {
            String base = properties.passport().publicBaseUrl();
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            return base + "/passports/" + passportUid;
        }
    }

    @GetMapping("/api/v1/passports/public/{passportUid}")
    @ResponseBody
    @Operation(summary = "Public JSON Digital Product Passport with HTTP ETag and Redis cache fallback (FR7, FR8, QA3, QA4)")
    public ResponseEntity<DigitalProductPassportSnapshot> getPublicPassportJson(
            @PathVariable String passportUid,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        PassportEnvelope envelope = passportViewService.getCurrentPassport(
                passportUid, CallerAudienceContext.publicConsumer());
        if (ifNoneMatch != null && ifNoneMatch.equals(envelope.etagHash())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(envelope.etagHash())
                    .build();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                .eTag(envelope.etagHash())
                .body(envelope.passport());
    }

    @GetMapping("/api/v1/passports/{passportUid}")
    @ResponseBody
    @Operation(summary = "Audience-scoped JSON passport view (PUBLIC, BRAND, or AUDITOR) enforced via Proxy pattern (FR8, QA3)")
    public ResponseEntity<DigitalProductPassportSnapshot> getAudienceScopedPassport(
            @PathVariable String passportUid,
            @RequestHeader(value = "X-Audience-Role", defaultValue = "PUBLIC") AudienceRole role,
            @RequestHeader(value = "X-Brand-Tenant", required = false) String brandTenantId
    ) {
        CallerAudienceContext caller = new CallerAudienceContext(role, brandTenantId);
        PassportEnvelope envelope = passportViewService.getCurrentPassport(passportUid, caller);
        return ResponseEntity.ok()
                .eTag(envelope.etagHash())
                .body(envelope.passport());
    }

    @GetMapping("/api/v1/passports/{passportUid}/versions/{versionNumber}")
    @ResponseBody
    @Operation(summary = "Retrieve a historical version of a Digital Product Passport (FR7)")
    public DigitalProductPassportSnapshot getHistoricalVersion(
            @PathVariable String passportUid,
            @PathVariable int versionNumber,
            @RequestHeader(value = "X-Audience-Role", defaultValue = "PUBLIC") AudienceRole role,
            @RequestHeader(value = "X-Brand-Tenant", required = false) String brandTenantId
    ) {
        CallerAudienceContext caller = new CallerAudienceContext(role, brandTenantId);
        return passportViewService.getPassportVersion(passportUid, versionNumber, caller).passport();
    }

    @GetMapping("/api/v1/passports/{passportUid}/versions")
    @ResponseBody
    @Operation(summary = "List all available version numbers of a Digital Product Passport (FR7)")
    public List<Integer> listPassportVersions(
            @PathVariable String passportUid,
            @RequestHeader(value = "X-Audience-Role", defaultValue = "PUBLIC") AudienceRole role,
            @RequestHeader(value = "X-Brand-Tenant", required = false) String brandTenantId
    ) {
        CallerAudienceContext caller = new CallerAudienceContext(role, brandTenantId);
        return passportViewService.listVersionNumbers(passportUid, caller);
    }
}
