package com.pte.scoring.internal.vendor;

import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;

import java.util.function.Supplier;

/**
 * Marks a scoring call as practice, so the shared scorers reach the practice scoring model (often a cheaper one)
 * instead of the exam model. Practice speaking never needs Azure: with the practice speech switch off, the model
 * hears the recording. The scorers resolve their connection on the calling thread before any HTTP is sent, so a
 * thread-bound flag set around the call is enough.
 */
public final class PracticeScoringScope {

    private static final ThreadLocal<Boolean> PRACTICE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private PracticeScoringScope() {
    }

    /** Runs {@code work} as practice scoring, restoring the previous state afterwards. */
    public static <T> T run(Supplier<T> work) {
        Boolean previous = PRACTICE.get();
        PRACTICE.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            PRACTICE.set(previous);
        }
    }

    /**
     * The practice slot while practice is being scored and the admin has bound it; otherwise the exam slot, so an
     * empty practice slot keeps practice on the exam configuration.
     */
    public static AiFeature pick(AiConnections connections, AiFeature exam, AiFeature practice) {
        return PRACTICE.get() && connections.resolve(practice).isPresent() ? practice : exam;
    }
}
