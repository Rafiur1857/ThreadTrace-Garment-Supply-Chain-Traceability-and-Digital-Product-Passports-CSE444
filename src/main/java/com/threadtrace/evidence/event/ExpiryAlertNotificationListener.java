package com.threadtrace.evidence.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * GoF Design Pattern #8: Observer Pattern Concrete Listener #1 (Serves FR5).
 * Records 30-day expiry warnings and expired evidence alerts.
 */
@Component
public class ExpiryAlertNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(ExpiryAlertNotificationListener.class);
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'");

    public record ExpiryAlertRecord(
            String alertType,
            String certificateCode,
            String detailMessage,
            OffsetDateTime triggeredAt
    ) {
        public String formattedTriggeredAt() {
            if (triggeredAt == null) {
                return "";
            }
            return DISPLAY_FMT.format(triggeredAt.withOffsetSameInstant(ZoneOffset.UTC));
        }
    }

    private final List<ExpiryAlertRecord> alerts = new CopyOnWriteArrayList<>();

    @EventListener
    public void onEvidenceExpiringSoon(EvidenceExpiringSoonEvent event) {
        String msg = String.format(
                "Certificate %s (%s) expires on %s (%d days remaining) — within 30-day threshold.",
                event.certificateCode(), event.certificateType(), event.validUntil(), event.daysRemaining());
        log.warn(msg);
        recordAlert(new ExpiryAlertRecord(
                "EXPIRING_WITHIN_30_DAYS",
                event.certificateCode(),
                msg,
                OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)
        ));
    }

    @EventListener
    public void onEvidenceExpired(EvidenceExpiredEvent event) {
        String msg = String.format(
                "Certificate %s (%s) EXPIRED on %s. Triggering automatic claim drop for %d linked lots.",
                event.certificateCode(), event.certifiedClaimType(), event.expiredOn(),
                event.directlyLinkedLotIds().size());
        log.error(msg);
        recordAlert(new ExpiryAlertRecord(
                "CERTIFICATE_EXPIRED",
                event.certificateCode(),
                msg,
                OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)
        ));
    }

    private void recordAlert(ExpiryAlertRecord record) {
        alerts.removeIf(existing ->
                existing.alertType().equals(record.alertType())
                        && existing.certificateCode().equals(record.certificateCode()));
        alerts.add(record);
    }

    public List<ExpiryAlertRecord> getActiveAlerts() {
        return List.copyOf(alerts);
    }
}
