package com.pte.assessment.internal.exception;

import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * A draft or retired template cannot be activated without an approval mark.
 * Returns 409 CONFLICT to distinguish from generic validation errors (400).
 */
public class ExamDefinitionNotApprovedException extends DomainException {

    public ExamDefinitionNotApprovedException() {
        super(HttpStatus.CONFLICT, ExamDefinitionConstants.TEMPLATE_NOT_APPROVED);
    }
}
