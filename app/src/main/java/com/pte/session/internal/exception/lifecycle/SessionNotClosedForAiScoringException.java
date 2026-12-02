package com.pte.session.internal.exception.lifecycle;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

public class SessionNotClosedForAiScoringException extends DomainException {

    public SessionNotClosedForAiScoringException() {
        super(HttpStatus.CONFLICT, SessionConstants.AI_SCORING_REQUIRES_CLOSED_SESSION,
                null, SessionConstants.AI_SCORING_REQUIRES_CLOSED_SESSION_MESSAGE);
    }
}
