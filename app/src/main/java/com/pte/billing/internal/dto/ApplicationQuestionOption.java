package com.pte.billing.internal.dto;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One option of a single-choice question, labelled in both languages. {@code value} is what an application stores, so
 * it stays the same when the labels are reworded; the admin can leave it blank and the server makes one up.
 */
public record ApplicationQuestionOption(
        @Size(max = 40, message = ApplicationQuestionConstants.OPTION_VALUE_INVALID)
        @Pattern(regexp = "^[A-Za-z0-9_.-]*$", message = ApplicationQuestionConstants.OPTION_VALUE_INVALID)
        String value,

        @NotBlank(message = ApplicationQuestionConstants.OPTION_LABEL_REQUIRED)
        @Size(max = 80, message = ApplicationQuestionConstants.OPTION_LABEL_MAX)
        String labelVi,

        @NotBlank(message = ApplicationQuestionConstants.OPTION_LABEL_REQUIRED)
        @Size(max = 80, message = ApplicationQuestionConstants.OPTION_LABEL_MAX)
        String labelEn) {
}
