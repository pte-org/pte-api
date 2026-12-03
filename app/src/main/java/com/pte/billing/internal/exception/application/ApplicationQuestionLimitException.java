package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Too many questions would be active on the application form at once. */
public class ApplicationQuestionLimitException extends DomainException {

    public ApplicationQuestionLimitException() {
        super(HttpStatus.CONFLICT, BillingConstants.APPLICATION_QUESTION_LIMIT_REACHED, null,
                BillingConstants.APPLICATION_QUESTION_LIMIT_MESSAGE);
    }
}
