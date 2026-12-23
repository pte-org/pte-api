package com.pte.session.internal.dto.response;

/** A fault in a question that can be found without judging its content. Safe to show without the answer key. */
public enum ExamItemIssue {
    /** No option is marked correct, or the typed key is empty. */
    NO_ANSWER,
    /** A single-answer question has more than one correct option, or a gap has more than one. */
    MULTIPLE_ANSWERS,
    /** The gaps in the passage and the gaps in the key do not match. */
    GAP_MISMATCH,
    /** The key is stored in a form the scorer cannot read, or points at a word that is not there. */
    INVALID_ANSWER,
    /** The written order of a re-order question differs from the order the scorer uses. */
    KEY_CONFLICT,
    /** Two options of the same question or gap read the same. */
    DUPLICATE_OPTIONS,
    MISSING_PROMPT,
    MISSING_AUDIO,
    MISSING_IMAGE,
    /** The transcript or source text the scorer compares against is empty. */
    MISSING_REFERENCE
}
