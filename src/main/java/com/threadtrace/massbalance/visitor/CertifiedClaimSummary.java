package com.threadtrace.massbalance.visitor;

import java.math.BigDecimal;
import java.util.List;

public record CertifiedClaimSummary(
        BigDecimal claimedOrganicPct,
        BigDecimal verifiedOrganicPct,
        BigDecimal claimedRecycledPct,
        BigDecimal verifiedRecycledPct,
        boolean allClaimsSupported,
        List<String> activeCertificateCodes,
        List<String> detectedAnomalies
) {
}
