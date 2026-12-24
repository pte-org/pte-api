package com.pte.overview.internal.dto.response.grading;

/**
 * Where an exam's results still wait, most urgent first: an exam is placed in the first stage that applies to it.
 * An exam with nothing left to grade, finalise or publish has no stage and is not listed.
 */
public enum ExamGradingStage {
    /** At least one answer's automatic scoring failed; the host has to score it again. */
    FAILED,
    /** Answers are still waiting for a score or being scored. */
    SCORING,
    /** Grading is frozen and every answer scored; the host still has to finalise the results. */
    AWAITING_FINALISATION,
    /** Reports exist that are not yet published to the students. */
    AWAITING_PUBLICATION
}
