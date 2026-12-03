package com.pte.scoring.internal.vendor;

import com.pte.scoring.internal.constant.ScoringPromptConstants;

import java.util.function.Supplier;

/**
 * The language the student reads the feedback in, held for one scoring call on the calling thread (the same way
 * {@code AiJobBudget} holds its deadline). Scorers build and send their prompts on this thread, so the model client can
 * add the instruction after whichever system prompt goes out, stored or built from the catalog. Unset, nothing is
 * added and the prompt decides, as it always has for exam scoring.
 */
public final class FeedbackLanguage {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private FeedbackLanguage() {
    }

    /** Runs {@code work} with {@code language} ("vi" or "en") as the feedback language; null or unknown sets none. */
    public static <T> T with(String language, Supplier<T> work) {
        String previous = CURRENT.get();
        String name = nameOf(language);
        if (name == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(name);
        }
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** {@code systemInstruction} with the feedback language instruction added, or unchanged when none is set. */
    public static String apply(String systemInstruction) {
        String name = CURRENT.get();
        if (name == null || systemInstruction == null) {
            return systemInstruction;
        }
        return systemInstruction + "\n\n" + ScoringPromptConstants.FEEDBACK_LANGUAGE_RULE.formatted(name);
    }

    /** Whether the feedback is asked for in English; none set means the practice default, Vietnamese. */
    public static boolean english() {
        return ScoringPromptConstants.FEEDBACK_LANGUAGE_EN_NAME.equals(CURRENT.get());
    }

    private static String nameOf(String language) {
        if (ScoringPromptConstants.FEEDBACK_LANGUAGE_VI.equals(language)) {
            return ScoringPromptConstants.FEEDBACK_LANGUAGE_VI_NAME;
        }
        if (ScoringPromptConstants.FEEDBACK_LANGUAGE_EN.equals(language)) {
            return ScoringPromptConstants.FEEDBACK_LANGUAGE_EN_NAME;
        }
        return null;
    }
}
