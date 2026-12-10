package com.pte.itembank.internal.generation.review;

import java.util.List;
import java.util.Map;

/**
 * What changed in the prompts a question was made with, and what the reviewer said about each added line. It is
 * advisory: it is shown to prove a prompt change took effect and never changes the verdict or the checks.
 *
 * @param versions  the prompt versions in use for this question, by role (writer, shared, reviewer)
 * @param added     the lines added since the previous applied version, each with the reviewer's assessment
 * @param removed   the lines removed since then (no assessment)
 * @param notTraced added lines beyond the cap, counted but not assessed
 */
public record PromptTrace(Map<String, Integer> versions, List<TracedLine> added, List<String> removed, int notTraced) {

    public static final String SOURCE_WRITER = "WRITER";
    public static final String SOURCE_SHARED = "SHARED";
    public static final String SOURCE_REVIEWER = "REVIEWER";

    public static final String MET = "met";
    public static final String NOT_MET = "notMet";
    public static final String NOT_APPLICABLE = "notApplicable";
    public static final String NOT_REPORTED = "notReported";

    public boolean hasChanges() {
        return !added.isEmpty() || !removed.isEmpty();
    }

    /** One added line. {@code id} is r1..rn for writer lines and the criterion key for a reviewer criterion. */
    public record TracedLine(String id, String source, String text, String verdict, String note) {

        public TracedLine withAssessment(String newVerdict, String newNote) {
            return new TracedLine(id, source, text, newVerdict, newNote);
        }
    }
}
