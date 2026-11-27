package com.threadtrace.passport.event;

import com.threadtrace.evidence.event.EvidenceExpiredEvent;
import com.threadtrace.passport.api.PassportPublicationService;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.repository.PassportVersionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * GoF Design Pattern #8: Observer Pattern Concrete Listener #2 (Serves FR5 & FR7).
 * When an EvidenceExpiredEvent fires, automatically recalculates and publishes
 * a new version of affected passports so expired claims are dropped immediately.
 */
@Component
public class PassportClaimRevocationListener {

    private static final Logger log = LoggerFactory.getLogger(PassportClaimRevocationListener.class);

    private final PassportVersionRepository passportVersionRepository;
    private final PassportPublicationService passportPublicationService;

    public PassportClaimRevocationListener(
            PassportVersionRepository passportVersionRepository,
            PassportPublicationService passportPublicationService
    ) {
        this.passportVersionRepository = passportVersionRepository;
        this.passportPublicationService = passportPublicationService;
    }

    @EventListener
    public void onEvidenceExpired(EvidenceExpiredEvent event) {
        List<PassportVersionEntity> currentPassports = passportVersionRepository.findByCurrentTrue();
        Set<UUID> processedLots = new LinkedHashSet<>();
        for (PassportVersionEntity current : currentPassports) {
            if (!processedLots.add(current.getShipmentLotId())) {
                continue;
            }
            log.info("Re-evaluating passport {} after expiration of certificate {}",
                    current.getPassportUid(), event.certificateCode());
            passportPublicationService.publishOrUpdatePassport(
                    current.getShipmentLotId(),
                    null,
                    Collections.emptyMap(),
                    "AUTO_REVOKE_EXPIRED_CERT:" + event.certificateCode()
            );
        }
    }
}
