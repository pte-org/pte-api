package com.pte.identity.internal.exception.student;

import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** The photo cannot be removed while the student is in an exam that has not finished; replace it instead. */
public class StudentPhotoInUseException extends DomainException {

    public StudentPhotoInUseException() {
        super(HttpStatus.CONFLICT, IdentityConstants.PHOTO_IN_USE);
    }
}
