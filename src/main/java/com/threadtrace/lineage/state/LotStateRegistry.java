package com.threadtrace.lineage.state;

import com.threadtrace.lineage.domain.LotStatus;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class LotStateRegistry {

    private final Map<LotStatus, LotLifecycleState> states = new EnumMap<>(LotStatus.class);

    public LotStateRegistry(List<LotLifecycleState> stateBeans) {
        for (LotLifecycleState state : stateBeans) {
            states.put(state.getStatus(), state);
        }
    }

    public LotLifecycleState getState(LotStatus status) {
        return states.get(status);
    }
}
