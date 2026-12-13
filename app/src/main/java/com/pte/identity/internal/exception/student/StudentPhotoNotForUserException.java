package com.pte.identity.internal.exception.student;

import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** A reference photo can only be kept for a student account. */
public class StudentPhotoNotForUserException extends DomainException {

    public StudentPhotoNotForUserException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, IdentityConstants.STUDENT_PHOTO_NOT_FOR_USER);
    }
}
