package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** An application question the admin tried to save breaks a rule that bean validation cannot express. */
public class ApplicationQuestionInvalidException extends DomainException {

    public ApplicationQuestionInvalidException(String userMessage) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, BillingConstants.APPLICATION_QUESTION_INVALID, null, userMessage);
    }
}
