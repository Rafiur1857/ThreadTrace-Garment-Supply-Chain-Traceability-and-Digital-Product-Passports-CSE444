package com.threadtrace.evidence.event;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * GoF Design Pattern #8: Observer Pattern Event (Serves FR5 & FR7).
 * Published when a certificate expires, triggering automatic revocation of dependent
 * claims and re-versioning of affected Digital Product Passports.
 */
public record EvidenceExpiredEvent(
        UUID evidenceId,
        String certificateCode,
        String certifiedClaimType,
        LocalDate expiredOn,
        List<UUID> directlyLinkedLotIds
) {
}
