package com.pte.assessment.dto.response;

/**
 * Planned duration of one Pearson part, in seconds, with the template's window for it. The frame values are null
 * when the template has no time frame; {@code canFitFrame} is then null too. {@code budgetSeconds} is the part time
 * the author set for Reading or Listening; when it is set, min and max equal it and there is no window to fit.
 */
public record PartTimeFeasibilityResponse(
        String part,
        long minSeconds,
        long maxSeconds,
        Integer frameMinSeconds,
        Integer frameMaxSeconds,
        Boolean canFitFrame,
        Long budgetSeconds) {

    /** A part planned from its items' times, without a part time set by the author. */
    public PartTimeFeasibilityResponse(String part, long minSeconds, long maxSeconds, Integer frameMinSeconds,
            Integer frameMaxSeconds, Boolean canFitFrame) {
        this(part, minSeconds, maxSeconds, frameMinSeconds, frameMaxSeconds, canFitFrame, null);
    }
}
