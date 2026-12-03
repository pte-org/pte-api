package com.pte.billing.internal.dto.response;

import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.dto.ApplicationQuestionOption;

import java.util.List;
import java.util.UUID;

/** A question as the public application form sees it: only what is needed to render and validate the input. */
public record PublicApplicationQuestionResponse(
        UUID publicId,
        String promptVi,
        String promptEn,
        ApplicationQuestionType questionType,
        Integer minValue,
        Integer maxValue,
        boolean required,
        List<ApplicationQuestionOption> options) {
}
