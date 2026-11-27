package com.threadtrace.integrity.api;

import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventEntity;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.repository.LotEventRepository;
import com.threadtrace.lineage.repository.LotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Requirement FR10: Events are SHA-256 hash-chained per lot, and a verification
 * endpoint proves that the events behind a lot or passport have not been altered.
 */
@Service
public class HashChainService {

    public static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";
    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final LotRepository lotRepository;
    private final LotEventRepository lotEventRepository;

    public HashChainService(LotRepository lotRepository, LotEventRepository lotEventRepository) {
        this.lotRepository = lotRepository;
        this.lotEventRepository = lotEventRepository;
    }

    public String computeEventHash(
            String prevEventHash,
            UUID lotId,
            int sequenceNo,
            LotEventType eventType,
            String processStep,
            BigDecimal inputQuantity,
            BigDecimal outputQuantity,
            UnitOfMeasure unit,
            OffsetDateTime occurredAt
    ) {
        String canonicalPayload = String.join("|",
                prevEventHash,
                lotId.toString(),
                Integer.toString(sequenceNo),
                eventType.name(),
                processStep.toUpperCase(),
                normalizeDecimal(inputQuantity),
                normalizeDecimal(outputQuantity),
                unit.name(),
                occurredAt.withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS).format(ISO_UTC)
        );
        return sha256Hex(canonicalPayload);
    }

    public record EventVerificationItem(
            int sequenceNo,
            UUID eventId,
            String eventType,
            String recordedPrevHash,
            String expectedPrevHash,
            String recordedEventHash,
            String recomputedEventHash,
            boolean valid
    ) {}

    public record LotHashVerificationReport(
            UUID lotId,
            String lotNumber,
            int totalEventsVerified,
            boolean chainIntact,
            String latestRecordedHash,
            List<EventVerificationItem> events
    ) {}

    @Transactional(readOnly = true)
    public LotHashVerificationReport verifyLotChain(UUID lotId) {
        LotEntity lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException("Lot not found: " + lotId));
        List<LotEventEntity> events = lotEventRepository.findByLotIdOrderBySequenceNoAsc(lotId);

        String expectedPrevHash = GENESIS_HASH;
        boolean allValid = true;
        List<EventVerificationItem> items = new ArrayList<>(events.size());

        for (LotEventEntity event : events) {
            String recomputed = computeEventHash(
                    expectedPrevHash,
                    event.getLotId(),
                    event.getSequenceNo(),
                    event.getEventType(),
                    event.getProcessStep(),
                    event.getInputQuantity(),
                    event.getOutputQuantity(),
                    event.getUnitOfMeasure(),
                    event.getOccurredAt()
            );
            boolean prevMatches = expectedPrevHash.equals(event.getPrevEventHash());
            boolean hashMatches = recomputed.equals(event.getEventHash());
            boolean itemValid = prevMatches && hashMatches;
            if (!itemValid) {
                allValid = false;
            }
            items.add(new EventVerificationItem(
                    event.getSequenceNo(),
                    event.getId(),
                    event.getEventType().name(),
                    event.getPrevEventHash(),
                    expectedPrevHash,
                    event.getEventHash(),
                    recomputed,
                    itemValid
            ));
            expectedPrevHash = event.getEventHash();
        }

        if (!events.isEmpty() && !expectedPrevHash.equals(lot.getLatestEventHash())) {
            allValid = false;
        }

        return new LotHashVerificationReport(
                lot.getId(),
                lot.getLotNumber(),
                events.size(),
                allValid,
                lot.getLatestEventHash(),
                items
        );
    }

    private static String normalizeDecimal(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
