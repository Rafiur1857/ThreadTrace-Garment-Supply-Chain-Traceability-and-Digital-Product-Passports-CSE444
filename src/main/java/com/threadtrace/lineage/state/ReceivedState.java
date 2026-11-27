package com.threadtrace.lineage.state;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

@Component
public class ReceivedState implements LotLifecycleState {

    @Override
    public LotStatus getStatus() {
        return LotStatus.RECEIVED;
    }

    @Override
    public LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged) {
        if (complianceFlagged) {
            return LotStatus.QUARANTINED;
        }
        return switch (eventType) {
            case RECEIVE, CORRECTION -> LotStatus.RECEIVED;
            case CUT, SEW, WASH_DYE, FINISH -> LotStatus.IN_PRODUCTION;
            case PACK -> LotStatus.PACKED;
            case SHIP -> throw new DomainRuleViolationException(
                    "INVALID_STATE_TRANSITION",
                    "A lot in RECEIVED status cannot be directly SHIPPED before production and packing.");
        };
    }
}
