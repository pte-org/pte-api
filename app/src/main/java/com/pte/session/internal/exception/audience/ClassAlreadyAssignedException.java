package com.pte.session.internal.exception.audience;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * The class is already an audience source of this scheduled exam. Assigning it again would enrol Students who joined
 * the class after publishing, which a published exam must not do.
 */
public class ClassAlreadyAssignedException extends DomainException {

    public ClassAlreadyAssignedException() {
        super(HttpStatus.CONFLICT, SessionConstants.CLASS_ALREADY_ASSIGNED);
    }
}
