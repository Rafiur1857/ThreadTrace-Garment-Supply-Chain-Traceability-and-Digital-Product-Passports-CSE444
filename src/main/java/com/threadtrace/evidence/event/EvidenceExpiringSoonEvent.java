package com.threadtrace.evidence.event;

import java.time.LocalDate;
import java.util.UUID;

/**
 * GoF Design Pattern #8: Observer Pattern Event (Serves FR5).
 * Published when a certificate is within 30 days of expiring.
 */
public record EvidenceExpiringSoonEvent(
        UUID evidenceId,
        String certificateCode,
        String certificateType,
        UUID partyId,
        LocalDate validUntil,
        long daysRemaining
) {
}
