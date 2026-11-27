package com.threadtrace.lineage.state;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

@Component
public class QuarantinedState implements LotLifecycleState {

    @Override
    public LotStatus getStatus() {
        return LotStatus.QUARANTINED;
    }

    @Override
    public LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged) {
        if (eventType != LotEventType.CORRECTION) {
            throw new DomainRuleViolationException(
                    "LOT_QUARANTINED_BLOCK",
                    "Lot is currently QUARANTINED due to a mass-balance or compliance violation. " +
                    "Only an immutable CORRECTION event can clear quarantine before further processing.");
        }
        return complianceFlagged ? LotStatus.QUARANTINED : LotStatus.IN_PRODUCTION;
    }
}
