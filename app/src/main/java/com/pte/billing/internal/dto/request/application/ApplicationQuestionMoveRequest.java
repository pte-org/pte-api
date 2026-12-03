package com.pte.billing.internal.dto.request.application;

import com.pte.billing.internal.constant.BillingConstants;
import jakarta.validation.constraints.NotNull;

public record ApplicationQuestionMoveRequest(
        @NotNull(message = BillingConstants.QUESTION_DIRECTION_REQUIRED)
        Direction direction) {

    public enum Direction { UP, DOWN }
}
