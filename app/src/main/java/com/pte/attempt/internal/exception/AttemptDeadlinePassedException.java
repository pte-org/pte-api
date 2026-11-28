package com.pte.attempt.internal.exception;

import com.pte.attempt.internal.constant.AttemptConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Thrown when an attempt to save or submit an answer arrives after the deadline (examEndTime + grace). */
public class AttemptDeadlinePassedException extends DomainException {

    public AttemptDeadlinePassedException(String userMessage) {
        super(HttpStatus.CONFLICT, AttemptConstants.ATTEMPT_DEADLINE_PASSED, null, userMessage);
    }

    public AttemptDeadlinePassedException() {
        super(HttpStatus.CONFLICT, AttemptConstants.ATTEMPT_DEADLINE_PASSED);
    }
}
