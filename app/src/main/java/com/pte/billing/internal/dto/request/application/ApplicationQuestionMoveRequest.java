package com.pte.billing.internal.dto.request.application;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import jakarta.validation.constraints.NotNull;

public record ApplicationQuestionMoveRequest(
        @NotNull(message = ApplicationQuestionConstants.QUESTION_DIRECTION_REQUIRED)
        Direction direction) {

    public enum Direction { UP, DOWN }
}
