package com.pte.enrollment.internal.exception;

import com.pte.enrollment.internal.constant.EnrollmentConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

public class ClassNotActiveException extends DomainException {

    public ClassNotActiveException() {
        super(HttpStatus.CONFLICT, EnrollmentConstants.CLASS_NOT_ACTIVE);
    }
}
