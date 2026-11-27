package com.threadtrace.lineage.state;

import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotStatus;

/**
 * GoF Design Pattern #7: State Pattern (Serves FR2, FR4).
 * Governs valid lot lifecycle transitions and blocks illegal operations
 * on Quarantined or Shipped lots.
 */
public interface LotLifecycleState {

    LotStatus getStatus();

    LotStatus validateAndTransition(LotEventType eventType, boolean complianceFlagged);
}
