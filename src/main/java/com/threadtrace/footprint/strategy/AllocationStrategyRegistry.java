package com.threadtrace.footprint.strategy;

import com.threadtrace.common.config.ThreadTraceProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AllocationStrategyRegistry {

    private final Map<String, FootprintAllocationStrategy> strategies = new HashMap<>();
    private final ThreadTraceProperties properties;

    public AllocationStrategyRegistry(List<FootprintAllocationStrategy> strategyBeans, ThreadTraceProperties properties) {
        this.properties = properties;
        for (FootprintAllocationStrategy strategy : strategyBeans) {
            strategies.put(strategy.getStrategyName().toUpperCase(), strategy);
        }
    }

    public FootprintAllocationStrategy getStrategy(String requestedStrategy) {
        String key = (requestedStrategy != null && !requestedStrategy.isBlank())
                ? requestedStrategy.toUpperCase()
                : properties.footprint().defaultAllocationStrategy().toUpperCase();
        return strategies.getOrDefault(key, strategies.get("BY_MASS"));
    }
}
