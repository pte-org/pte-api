package com.pte.itembank.internal.generation.llm;

import com.pte.shared.ai.AiFeature;

import java.util.EnumMap;
import java.util.Map;

/**
 * The model that last answered each generation feature on this thread. An item is generated, reviewed and drawn on one
 * worker thread, so the writer records the model that really produced it, the backup included, instead of the
 * configured one.
 */
public final class AnsweredModels {

    private static final ThreadLocal<Map<AiFeature, String>> LAST = ThreadLocal.withInitial(
            () -> new EnumMap<>(AiFeature.class));

    private AnsweredModels() {
    }

    static void record(AiFeature feature, String model) {
        LAST.get().put(feature, model);
    }

    /** The model that answered, or {@code fallback} when this thread made no such call. */
    public static String of(AiFeature feature, String fallback) {
        String model = LAST.get().get(feature);
        return model == null ? fallback : model;
    }

    /** Call when an item is done, so the next item on this thread starts clean. */
    public static void clear() {
        LAST.remove();
    }
}
