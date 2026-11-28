package com.pte.shared.ai;

/** Platform AI capabilities that can be enabled/disabled via settings. */
public enum AiCapability {
    /** AI-powered question generation (exam and practice). */
    QUESTION_GENERATION,
    /** AI-powered exam scoring via rubric or provider. */
    EXAM_SCORING,
    /** AI-powered practice scoring. */
    PRACTICE_SCORING,
    /** AI-powered chat. */
    CHAT
}
