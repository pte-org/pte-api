package com.pte.scoring.internal.constant;

public final class ScoreReviewConstants {

    public static final String PUBLISHED_LOCK = "SCORE_REVIEW_LOCKED_AFTER_PUBLICATION";
    public static final String PUBLISHED_LOCK_MESSAGE = "Scores cannot be changed after reports are published.";
    public static final String REASON_SCORING_METHOD_UNAVAILABLE = "SCORING_METHOD_UNAVAILABLE";
    public static final String REASON_NO_SELECTED_SOURCE = "NO_SELECTED_SOURCE";
    public static final String REASON_AI_SCORE_NOT_PUBLISHABLE = "AI_SCORE_NOT_PUBLISHABLE";
    public static final String REASON_EXAMINER_SCORE_NOT_SUBMITTED = "EXAMINER_SCORE_NOT_SUBMITTED";
    public static final String REASON_SELECTED_SCORE_UNAVAILABLE = "SELECTED_SCORE_UNAVAILABLE";
    public static final String REASON_OBJECTIVE_NOT_SCORED = "OBJECTIVE_NOT_SCORED";
    public static final String MANUAL_EXAMINER_SELECTION_PROHIBITED = "MANUAL_EXAMINER_SELECTION_PROHIBITED";
    public static final String MANUAL_EXAMINER_SELECTION_PROHIBITED_MESSAGE =
            "Host score source selection and teacher scores are prohibited in MANUAL_EXAMINER sessions.";

    private ScoreReviewConstants() {
    }
}
