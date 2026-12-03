package com.pte.billing.internal.exception.application;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

public class ApplicationQuestionNotFoundException extends DomainException {

    public ApplicationQuestionNotFoundException() {
        super(HttpStatus.NOT_FOUND, BillingConstants.APPLICATION_QUESTION_NOT_FOUND);
    }
}
