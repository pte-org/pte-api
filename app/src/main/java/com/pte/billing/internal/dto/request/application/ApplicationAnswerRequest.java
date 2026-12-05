package com.pte.billing.internal.dto.request.application;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** One answer on the public application; the server validates it against the question's type. */
public record ApplicationAnswerRequest(
        @NotNull(message = ApplicationQuestionConstants.QUESTION_ID_REQUIRED)
        UUID questionId,

        @Size(max = ApplicationQuestionConstants.ANSWER_LONG_TEXT_MAX, message = ApplicationQuestionConstants.ANSWER_VALUE_MAX)
        String answer) {
}
