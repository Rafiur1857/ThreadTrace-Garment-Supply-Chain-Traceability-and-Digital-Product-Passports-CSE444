package com.threadtrace.lineage.state;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

@Component
public class InProductionState implements LotLifecycleState {

    @Override
    public LotStatus getStatus() {
        return LotStatus.IN_PRODUCTION;
    }

    @Override
    public LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged) {
        if (complianceFlagged) {
            return LotStatus.QUARANTINED;
        }
        return switch (eventType) {
            case CUT, SEW, WASH_DYE, FINISH, CORRECTION -> LotStatus.IN_PRODUCTION;
            case PACK -> LotStatus.PACKED;
            case RECEIVE -> throw new DomainRuleViolationException(
                    "INVALID_STATE_TRANSITION",
                    "A lot already IN_PRODUCTION cannot record a duplicate RECEIVE event.");
            case SHIP -> throw new DomainRuleViolationException(
                    "INVALID_STATE_TRANSITION",
                    "A lot IN_PRODUCTION must transition through PACK before SHIP.");
        };
    }
}
