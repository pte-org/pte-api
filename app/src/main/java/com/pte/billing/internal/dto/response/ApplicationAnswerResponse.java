package com.pte.billing.internal.dto.response;

import com.pte.billing.domain.enums.ApplicationQuestionType;

import java.util.UUID;

/**
 * An answer together with the question as it read when the application was submitted. This exact shape is what is
 * stored in {@code organizations.application_answers}, so editing a question later never changes it.
 * {@code answer} is null when an optional question was skipped.
 */
public record ApplicationAnswerResponse(
        UUID questionId,
        String promptVi,
        String promptEn,
        ApplicationQuestionType questionType,
        boolean required,
        String answer,
        /** For a single-choice answer: the label of the chosen option as it read at submission; null otherwise. */
        String answerLabelVi,
        String answerLabelEn) {
}
