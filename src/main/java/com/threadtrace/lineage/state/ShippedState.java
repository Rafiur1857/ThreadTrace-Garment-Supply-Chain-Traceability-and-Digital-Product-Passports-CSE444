package com.threadtrace.lineage.state;

import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

@Component
public class ShippedState implements LotLifecycleState {

    @Override
    public LotStatus getStatus() {
        return LotStatus.SHIPPED;
    }

    @Override
    public LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged) {
        if (eventType == LotEventType.CORRECTION) {
            return complianceFlagged ? LotStatus.QUARANTINED : LotStatus.SHIPPED;
        }
        throw new DomainRuleViolationException(
                "LOT_ALREADY_SHIPPED",
                "A SHIPPED lot is terminal and cannot accept manufacturing event: " + eventType);
    }
}
