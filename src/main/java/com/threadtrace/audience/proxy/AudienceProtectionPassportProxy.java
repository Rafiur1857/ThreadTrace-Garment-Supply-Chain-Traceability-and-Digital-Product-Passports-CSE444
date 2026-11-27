package com.threadtrace.audience.proxy;

import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.common.error.ConfidentialAccessException;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * GoF Design Pattern #6: Proxy Pattern — Protection Proxy (Serves FR8, QA3).
 * Enforces:
 * 1. Cross-brand isolation: A BRAND caller may never view another brand's passport (HTTP 403).
 * 2. Confidential field stripping: PUBLIC and BRAND views never expose confidentialAuditorDetails
 *    (unitPriceUsd, exactAddress, workerCount).
 */
@Service
@Primary
public class AudienceProtectionPassportProxy implements PassportViewService {

    private final DefaultPassportViewService delegate;

    public AudienceProtectionPassportProxy(DefaultPassportViewService delegate) {
        this.delegate = delegate;
    }

    @Override
    public PassportEnvelope getCurrentPassport(String passportUid, CallerAudienceContext caller) {
        validateCallerContext(caller);
        PassportEnvelope envelope = delegate.getCurrentPassport(passportUid, caller);
        enforceTenantAndRedactionRules(envelope.passport(), caller);
        return sanitizeEnvelopeIfRequired(envelope, caller.role());
    }

    @Override
    public PassportEnvelope getPassportVersion(String passportUid, int versionNumber, CallerAudienceContext caller) {
        validateCallerContext(caller);
        PassportEnvelope envelope = delegate.getPassportVersion(passportUid, versionNumber, caller);
        enforceTenantAndRedactionRules(envelope.passport(), caller);
        return sanitizeEnvelopeIfRequired(envelope, caller.role());
    }

    @Override
    public List<Integer> listVersionNumbers(String passportUid, CallerAudienceContext caller) {
        validateCallerContext(caller);
        PassportEnvelope current = delegate.getCurrentPassport(passportUid, caller);
        enforceTenantAndRedactionRules(current.passport(), caller);
        return delegate.listVersionNumbers(passportUid, caller);
    }

    private void validateCallerContext(CallerAudienceContext caller) {
        if (caller.role() == AudienceRole.BRAND
                && (caller.brandTenantId() == null || caller.brandTenantId().isBlank())) {
            throw new ConfidentialAccessException(
                    "BRAND role requires a valid X-Brand-Tenant header identifying the brand.");
        }
    }

    private void enforceTenantAndRedactionRules(
            DigitalProductPassportSnapshot snapshot,
            CallerAudienceContext caller
    ) {
        if (caller.role() == AudienceRole.BRAND
                && !snapshot.brandTenantId().equalsIgnoreCase(caller.brandTenantId())) {
            throw new ConfidentialAccessException(
                    "Cross-brand access refused: Brand '" + caller.brandTenantId()
                            + "' is not authorized to view passport owned by '" + snapshot.brandTenantId() + "'.");
        }
    }

    private PassportEnvelope sanitizeEnvelopeIfRequired(PassportEnvelope envelope, AudienceRole role) {
        if (role == AudienceRole.AUDITOR) {
            return envelope;
        }
        DigitalProductPassportSnapshot orig = envelope.passport();
        if (orig.confidentialAuditorDetails() == null || orig.confidentialAuditorDetails().isEmpty()) {
            return envelope;
        }
        DigitalProductPassportSnapshot redacted = new DigitalProductPassportSnapshot(
                orig.passportUid(),
                orig.versionNumber(),
                orig.shipmentLotId(),
                orig.shipmentLotNumber(),
                orig.styleCode(),
                orig.brandTenantId(),
                orig.productDescription(),
                orig.fiberComposition(),
                orig.verifiedOrganicPct(),
                orig.verifiedRecycledPct(),
                orig.activeCertifications(),
                orig.originByProcessStep(),
                orig.careAndRepairGuidance(),
                orig.endOfLifeGuidance(),
                orig.footprintPerPiece(),
                orig.hashChainVerified(),
                orig.qrCodeUrl(),
                orig.customPassportFields(),
                Collections.emptyList(),
                role == AudienceRole.PUBLIC ? Collections.emptyList() : orig.complianceWarnings(),
                orig.generatedAt()
        );
        return new PassportEnvelope(redacted, envelope.rawJson(), envelope.etagHash(), envelope.versionNumber());
    }
}
