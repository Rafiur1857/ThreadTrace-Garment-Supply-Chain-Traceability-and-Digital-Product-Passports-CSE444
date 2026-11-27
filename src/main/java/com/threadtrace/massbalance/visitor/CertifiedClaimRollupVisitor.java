package com.threadtrace.massbalance.visitor;

import com.threadtrace.lineage.composite.CompositeTransformedLotNode;
import com.threadtrace.lineage.composite.LeafSourceLotNode;
import com.threadtrace.lineage.composite.LineageContributionEdge;
import com.threadtrace.lineage.visitor.LineageVisitor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * GoF Design Pattern #2: Visitor Pattern — Concrete Visitor for FR4, FR5 & QA2.
 * Computes verified organic and recycled percentages through the lineage tree,
 * checks active non-expired certificates, detects orphan lots (QA2), and ensures
 * no published claim ever exceeds certified input.
 */
public class CertifiedClaimRollupVisitor implements LineageVisitor<CertifiedClaimSummary> {

    public record LotEvidenceSnapshot(
            boolean hasValidOrganicCert,
            boolean hasValidRecycledCert,
            boolean hasExpiredCert,
            List<String> activeCertCodes,
            List<String> expiredCertCodes
    ) {}

    private final Function<UUID, LotEvidenceSnapshot> evidenceLookup;

    public CertifiedClaimRollupVisitor(Function<UUID, LotEvidenceSnapshot> evidenceLookup) {
        this.evidenceLookup = evidenceLookup;
    }

    @Override
    public CertifiedClaimSummary visitLeaf(LeafSourceLotNode leaf) {
        List<String> anomalies = new ArrayList<>();
        if (!leaf.hasReceiveEvent()) {
            anomalies.add("ORPHAN_LOT_DETECTED: Source lot " + leaf.getLotNumber() + " has no upstream RECEIVE event.");
        }
        if (leaf.isComplianceFlagged() && leaf.getComplianceFlagReason() != null) {
            anomalies.add(leaf.getComplianceFlagReason());
        }

        LotEvidenceSnapshot evidence = evidenceLookup.apply(leaf.getLotId());
        if (evidence.hasExpiredCert()) {
            anomalies.add("EXPIRED_CERTIFICATE: Lot " + leaf.getLotNumber()
                    + " references expired certificate(s): " + evidence.expiredCertCodes());
        }

        BigDecimal verifiedOrganic = (leaf.hasReceiveEvent() && evidence.hasValidOrganicCert())
                ? leaf.getClaimedOrganicPct()
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal verifiedRecycled = (leaf.hasReceiveEvent() && evidence.hasValidRecycledCert())
                ? leaf.getClaimedRecycledPct()
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (leaf.getClaimedOrganicPct().compareTo(verifiedOrganic) > 0) {
            anomalies.add("UNSUPPORTED_ORGANIC_CLAIM: Lot " + leaf.getLotNumber()
                    + " claims " + leaf.getClaimedOrganicPct() + "% organic without valid active GOTS/organic evidence.");
        }
        if (leaf.getClaimedRecycledPct().compareTo(verifiedRecycled) > 0) {
            anomalies.add("UNSUPPORTED_RECYCLED_CLAIM: Lot " + leaf.getLotNumber()
                    + " claims " + leaf.getClaimedRecycledPct() + "% recycled without valid active GRS/recycled evidence.");
        }

        return new CertifiedClaimSummary(
                leaf.getClaimedOrganicPct(),
                verifiedOrganic,
                leaf.getClaimedRecycledPct(),
                verifiedRecycled,
                anomalies.isEmpty(),
                evidence.activeCertCodes(),
                anomalies
        );
    }

    @Override
    public CertifiedClaimSummary visitComposite(CompositeTransformedLotNode composite) {
        List<String> anomalies = new ArrayList<>();
        Set<String> activeCerts = new LinkedHashSet<>();

        if (composite.isComplianceFlagged() && composite.getComplianceFlagReason() != null) {
            anomalies.add(composite.getComplianceFlagReason());
        }

        LotEvidenceSnapshot selfEvidence = evidenceLookup.apply(composite.getLotId());
        activeCerts.addAll(selfEvidence.activeCertCodes());
        if (selfEvidence.hasExpiredCert()) {
            anomalies.add("EXPIRED_CERTIFICATE: Lot " + composite.getLotNumber()
                    + " references expired certificate(s): " + selfEvidence.expiredCertCodes());
        }

        BigDecimal totalInputMass = BigDecimal.ZERO;
        BigDecimal weightedVerifiedOrganic = BigDecimal.ZERO;
        BigDecimal weightedVerifiedRecycled = BigDecimal.ZERO;

        for (LineageContributionEdge edge : composite.getUpstreamContributions()) {
            CertifiedClaimSummary parentClaim = edge.parentNode().accept(this);
            anomalies.addAll(parentClaim.detectedAnomalies());
            activeCerts.addAll(parentClaim.activeCertificateCodes());

            BigDecimal mass = edge.contributedMassKg();
            totalInputMass = totalInputMass.add(mass);
            weightedVerifiedOrganic = weightedVerifiedOrganic.add(mass.multiply(parentClaim.verifiedOrganicPct()));
            weightedVerifiedRecycled = weightedVerifiedRecycled.add(mass.multiply(parentClaim.verifiedRecycledPct()));
        }

        BigDecimal maxSupportedOrganic = totalInputMass.compareTo(BigDecimal.ZERO) > 0
                ? weightedVerifiedOrganic.divide(totalInputMass, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal maxSupportedRecycled = totalInputMass.compareTo(BigDecimal.ZERO) > 0
                ? weightedVerifiedRecycled.divide(totalInputMass, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (composite.getClaimedOrganicPct().compareTo(maxSupportedOrganic) > 0) {
            anomalies.add(String.format(
                    "OVER_CLAIMED_ORGANIC: Lot %s claims %.2f%% organic but certified lineage supports at most %.2f%%.",
                    composite.getLotNumber(), composite.getClaimedOrganicPct(), maxSupportedOrganic));
        }
        if (composite.getClaimedRecycledPct().compareTo(maxSupportedRecycled) > 0) {
            anomalies.add(String.format(
                    "OVER_CLAIMED_RECYCLED: Lot %s claims %.2f%% recycled but certified lineage supports at most %.2f%%.",
                    composite.getLotNumber(), composite.getClaimedRecycledPct(), maxSupportedRecycled));
        }

        BigDecimal finalVerifiedOrganic = composite.getClaimedOrganicPct().min(maxSupportedOrganic);
        BigDecimal finalVerifiedRecycled = composite.getClaimedRecycledPct().min(maxSupportedRecycled);

        return new CertifiedClaimSummary(
                composite.getClaimedOrganicPct(),
                finalVerifiedOrganic,
                composite.getClaimedRecycledPct(),
                finalVerifiedRecycled,
                anomalies.isEmpty(),
                new ArrayList<>(activeCerts),
                anomalies
        );
    }
}
