package com.pte.itembank.internal.generation.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.pte.itembank.domain.enums.CefrLevel;
import java.util.Map;

/**
 * Result of a review. Verdict is PASS or FAIL. Checks map to specific evaluation areas.
 * If any check has ok=false, or if estimated CEFR differs by 2+ bands from target, verdict is FAIL.
 */
@JsonIgnoreProperties(ignoreUnknown = true) // a question saved earlier may carry fields no longer written
public record ReviewVerdict(
    String verdict, // "PASS" or "FAIL"
    Map<String, CheckResult> checks,
    String fixSuggestion,
    /** The task prompt's requirements judged as checks, by check key; empty when none were judged. */
    Map<String, String> requirements,
    /** True when the reviewer prompt had no criteria, so the question was kept without a review. */
    Boolean skipped) {

    public ReviewVerdict {
        // In the order the prompt lists them, which is the order they are shown.
        requirements = requirements == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(requirements));
        skipped = Boolean.TRUE.equals(skipped);
    }

    public ReviewVerdict(String verdict, Map<String, CheckResult> checks, String fixSuggestion) {
        this(verdict, checks, fixSuggestion, Map.of(), false);
    }

    /** No criterion is left to review against: the question passes without a review. */
    public static ReviewVerdict notReviewed() {
        return new ReviewVerdict("PASS", Map.of(), "", Map.of(), true);
    }

    public ReviewVerdict withRequirements(Map<String, String> judged) {
        return new ReviewVerdict(verdict, checks, fixSuggestion, judged, skipped);
    }

    /**
     * One check; {@code estimated} is the CEFR level the reviewer judged (only set on {@code cefrFit}). A check that is
     * not {@code applicable} is a checklist line the reviewer could not judge (empty or meaningless): it neither
     * passes nor fails the question.
     */
    public record CheckResult(boolean ok, String note, String estimated, Boolean applicable) {

        /** A result stored before checks could be not applicable has no value: it was judged. */
        public CheckResult {
            applicable = applicable == null ? Boolean.TRUE : applicable;
        }

        public CheckResult(boolean ok, String note, String estimated) {
            this(ok, note, estimated, true);
        }

        public CheckResult(boolean ok, String note) {
            this(ok, note, null);
        }
    }

    public boolean isPassed() {
        return "PASS".equalsIgnoreCase(verdict);
    }

    public boolean isEstimatedCefrOutOfBands(CefrLevel target) {
        CheckResult cefrCheck = checks.get("cefrFit");
        if (cefrCheck == null) {
            return false;
        }
        try {
            String estimatedStr = cefrCheck.estimated() != null && !cefrCheck.estimated().isBlank()
                    ? cefrCheck.estimated().trim().toUpperCase(java.util.Locale.ROOT)
                    : cefrCheck.note() == null ? null : extractCefrLevel(cefrCheck.note());
            if (estimatedStr != null) {
                CefrLevel estimated = CefrLevel.valueOf(estimatedStr);
                int diff = Math.abs(target.ordinal() - estimated.ordinal());
                return diff >= 2;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return false;
    }

    private String extractCefrLevel(String note) {
        for (CefrLevel level : CefrLevel.values()) {
            if (note.contains(level.name())) {
                return level.name();
            }
        }
        return null;
    }
}
