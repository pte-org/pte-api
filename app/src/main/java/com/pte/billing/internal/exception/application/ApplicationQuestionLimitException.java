package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Too many questions would be active on the application form at once. */
public class ApplicationQuestionLimitException extends DomainException {

    public ApplicationQuestionLimitException() {
        super(HttpStatus.CONFLICT, ApplicationQuestionConstants.APPLICATION_QUESTION_LIMIT_REACHED, null,
                ApplicationQuestionConstants.APPLICATION_QUESTION_LIMIT_MESSAGE);
    }
}
