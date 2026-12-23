package com.pte.itembank.internal.generation.review;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What the writer is told when the reviewer refuses a draft: every check that failed with the rule it stands for and
 * the reviewer's note, then the reviewer's fix. The writer never reads the reviewer prompt, so a rule an editor wrote
 * there (a topic note, a checklist line) only reaches it through this; one fix sentence alone left it guessing.
 */
public final class ReviewFeedback {

    static final String FAILED_HEADING = "The reviewer failed these checks:";
    static final String FIX_HEADING = "How to fix it:";
    /** Rules that pull apart are met together where possible, rather than dropping one to pass the other. */
    static final String RECONCILE = "Meet every failed check in the new draft. Where the checks seem to conflict, "
            + "write a draft that satisfies as many of them as possible at once (for example, combine the topics "
            + "they ask for) instead of dropping one of them.";
    private static final String BULLET = "- ";
    private static final String LABEL_END = ": ";
    private static final String LINE = "\n";
    private static final Map<String, String> BUILT_IN = ReviewPromptContent.CHECKS.stream()
            .collect(Collectors.toMap(ReviewPromptContent.Check::key, ReviewPromptContent.Check::question));

    private ReviewFeedback() {
    }

    /** The feedback for the next round; the bare fix when the reviewer named no failed check. */
    public static String of(ReviewVerdict verdict) {
        String fix = verdict.fixSuggestion() == null ? "" : verdict.fixSuggestion().strip();
        String failed = verdict.checks() == null ? "" : verdict.checks().entrySet().stream()
                .filter(entry -> entry.getValue() != null && !entry.getValue().ok() && entry.getValue().applicable())
                .map(entry -> BULLET + label(entry.getKey(), verdict.requirements()::get) + LABEL_END
                        + noteOf(entry.getValue()))
                .collect(Collectors.joining(LINE));
        if (failed.isEmpty()) {
            return fix;
        }
        StringBuilder feedback = new StringBuilder(FAILED_HEADING).append(LINE).append(failed);
        if (!fix.isEmpty()) {
            feedback.append(LINE).append(LINE).append(FIX_HEADING).append(LINE).append(fix);
        }
        return feedback.append(LINE).append(LINE).append(RECONCILE).toString();
    }

    /** The rule a check stands for: a requirement's or note's own text, a built-in question, else its key. */
    private static String label(String key, Function<String, String> requirementText) {
        String requirement = requirementText.apply(key);
        if (requirement != null && !requirement.isBlank()) {
            return requirement;
        }
        String question = BUILT_IN.get(key);
        return question == null ? key : key + " (" + question + ")";
    }

    private static String noteOf(ReviewVerdict.CheckResult result) {
        return result.note() == null || result.note().isBlank() ? "failed" : result.note().strip();
    }
}
