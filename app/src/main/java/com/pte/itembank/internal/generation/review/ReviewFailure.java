package com.pte.itembank.internal.generation.review;

import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Why a question no round got through review failed, in the review's own words: each criterion the last review
 * failed, by the name the editor gave it, with the reviewer's note. The writer prompt's requirements are left to the
 * pipeline as on the review screens; the reviewer's fix stands in when no shown criterion failed.
 */
public final class ReviewFailure {

    /** A writer prompt requirement: checked, but not a criterion of the reviewer prompt. */
    private static final Pattern WRITER_REQUIREMENT = Pattern.compile("^req-\\d+$");
    private static final String LABEL_END = ": ";
    private static final String LINE = "\n";

    private ReviewFailure() {
    }

    /** One line per failed criterion ("name: note"), else the reviewer's fix; empty when the review said neither. */
    public static String note(ReviewVerdict verdict, Map<String, String> criterionNames) {
        String failed = verdict.checks() == null ? "" : verdict.checks().entrySet().stream()
                .filter(entry -> entry.getValue() != null && !entry.getValue().ok() && entry.getValue().applicable())
                .filter(entry -> !WRITER_REQUIREMENT.matcher(entry.getKey()).matches())
                .map(entry -> nameOf(entry.getKey(), verdict.requirements(), criterionNames) + LABEL_END
                        + (entry.getValue().note() == null ? "" : entry.getValue().note().strip()))
                .collect(Collectors.joining(LINE));
        if (!failed.isEmpty()) {
            return failed;
        }
        return verdict.fixSuggestion() == null ? "" : verdict.fixSuggestion().strip();
    }

    /** A section's own text (a note an editor added), else the checklist name, else the key. */
    private static String nameOf(String key, Map<String, String> requirements, Map<String, String> names) {
        String text = requirements == null ? null : requirements.get(key);
        if (text != null && !text.isBlank()) {
            return text;
        }
        return names.getOrDefault(key, key);
    }
}
