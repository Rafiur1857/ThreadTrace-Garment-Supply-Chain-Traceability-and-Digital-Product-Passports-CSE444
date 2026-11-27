package com.threadtrace.lineage.state;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

@Component
public class PackedState implements LotLifecycleState {

    @Override
    public LotStatus getStatus() {
        return LotStatus.PACKED;
    }

    @Override
    public LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged) {
        if (complianceFlagged) {
            return LotStatus.QUARANTINED;
        }
        return switch (eventType) {
            case SHIP -> LotStatus.SHIPPED;
            case PACK, CORRECTION -> LotStatus.PACKED;
            default -> throw new DomainRuleViolationException(
                    "INVALID_STATE_TRANSITION",
                    "A PACKED lot can only accept SHIP or CORRECTION events, not " + eventType);
        };
    }
}
