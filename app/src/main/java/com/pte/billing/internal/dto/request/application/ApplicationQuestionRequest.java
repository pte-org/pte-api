package com.pte.billing.internal.dto.request.application;

import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.dto.ApplicationQuestionOption;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Create or replace a screening question; {@code minValue}/{@code maxValue} apply to NUMBER questions only. */
public record ApplicationQuestionRequest(
        @NotBlank(message = BillingConstants.QUESTION_PROMPT_VI_REQUIRED)
        @Size(max = 500, message = BillingConstants.QUESTION_PROMPT_MAX)
        String promptVi,

        @NotBlank(message = BillingConstants.QUESTION_PROMPT_EN_REQUIRED)
        @Size(max = 500, message = BillingConstants.QUESTION_PROMPT_MAX)
        String promptEn,

        @NotNull(message = BillingConstants.QUESTION_TYPE_REQUIRED)
        ApplicationQuestionType questionType,

        Integer minValue,
        Integer maxValue,
        boolean required,
        boolean active,

        /** The choices of a SINGLE_CHOICE question; ignored for every other kind. */
        @Valid
        @Size(max = BillingConstants.OPTIONS_MAX, message = BillingConstants.OPTIONS_COUNT_MESSAGE)
        List<ApplicationQuestionOption> options) {
}
