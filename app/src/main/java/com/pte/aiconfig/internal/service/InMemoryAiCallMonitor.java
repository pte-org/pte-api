package com.pte.aiconfig.internal.service;

import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiFeature;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The last outcome of every feature on this instance; lost on restart, which is fine for a status dot. */
@Component
public class InMemoryAiCallMonitor implements AiCallMonitor {

    public record LastCall(Outcome outcome, String code, Instant at) {
    }

    private final Map<AiFeature, LastCall> last = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryAiCallMonitor(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void record(AiFeature feature, Outcome outcome, String code) {
        last.put(feature, new LastCall(outcome, code, clock.instant()));
    }

    public LastCall last(AiFeature feature) {
        return last.get(feature);
    }
}
