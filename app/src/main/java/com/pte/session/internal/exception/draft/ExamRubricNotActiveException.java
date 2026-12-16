package com.pte.session.internal.exception.draft;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** An exam cannot be generated: its paper pins the active scoring rubric version and none is active. */
public class ExamRubricNotActiveException extends DomainException {

    public ExamRubricNotActiveException() {
        super(HttpStatus.CONFLICT, SessionConstants.EXAM_RUBRIC_NOT_ACTIVE, null,
                SessionConstants.EXAM_RUBRIC_NOT_ACTIVE_FRIENDLY);
    }
}
