package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

public class ApplicationQuestionNotFoundException extends DomainException {

    public ApplicationQuestionNotFoundException() {
        super(HttpStatus.NOT_FOUND, ApplicationQuestionConstants.APPLICATION_QUESTION_NOT_FOUND);
    }
}
