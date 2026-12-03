package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.UUID;

/**
 * An application answer is missing or does not fit its question. The body names the question and a stable reason
 * code so the form can show the message under the right field.
 */
public class ApplicationAnswerInvalidException extends DomainException {

    public ApplicationAnswerInvalidException(UUID questionId, String reason) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, BillingConstants.APPLICATION_ANSWER_INVALID,
                Map.of(BillingConstants.ANSWER_FIELD_QUESTION_ID, String.valueOf(questionId),
                        BillingConstants.ANSWER_FIELD_REASON, reason));
    }
}
