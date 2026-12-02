package com.pte.billing.internal.dto.response;

import com.pte.billing.domain.enums.ApplicationQuestionType;

import java.util.UUID;

/** A question as the platform admin sees it, with its switches and position. */
public record ApplicationQuestionResponse(
        UUID publicId,
        String promptVi,
        String promptEn,
        ApplicationQuestionType questionType,
        Integer minValue,
        Integer maxValue,
        boolean required,
        boolean active,
        int sortOrder) {
}
