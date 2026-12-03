package com.pte.billing.internal.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.pte.billing.domain.enums.ApplicationQuestionType;

import java.util.UUID;

/**
 * One element of {@code organizations.application_answers}: an answer with the question as it read at submission.
 * This is the stored format, kept apart from the API response on purpose: rows already written must stay readable,
 * so fields here may be added (readers ignore what they do not know) but never renamed or removed.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StoredApplicationAnswer(
        UUID questionId,
        String promptVi,
        String promptEn,
        ApplicationQuestionType questionType,
        boolean required,
        String answer,
        String answerLabelVi,
        String answerLabelEn) {
}
