package com.pte.session.internal.exception.enrollment;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** A student without a reference photo cannot be put on an exam roster: the proctor checks them in by that photo. */
public class StudentPhotoMissingException extends DomainException {

    public StudentPhotoMissingException() {
        super(HttpStatus.CONFLICT, SessionConstants.MISSING_PHOTO);
    }
}
