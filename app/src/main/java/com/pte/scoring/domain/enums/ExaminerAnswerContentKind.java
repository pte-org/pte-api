package com.pte.scoring.domain.enums;

/** Safe response-content variants exposed by the blind Examiner API. */
public enum ExaminerAnswerContentKind {
    AUDIO,
    TEXT,
    SELECTION,
    POSITIONAL_SELECTION,
    WORD_INDICES,
    /** No answer was given: the question was skipped or ran out of time. */
    EMPTY,
    UNRECOGNIZED
}
