package com.pte.session.internal.exception.capacity;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The proctor already supervises another exam at an overlapping time. */
public class ProctorTimeConflictException extends DomainException {

    public ProctorTimeConflictException(UUID conflictingSessionPublicId, String conflictingSessionName) {
        super(HttpStatus.CONFLICT, SessionConstants.PROCTOR_TIME_CONFLICT,
                Map.of("conflictingSessionPublicId", conflictingSessionPublicId,
                        "conflictingSessionName", conflictingSessionName == null
                                ? conflictingSessionPublicId.toString() : conflictingSessionName),
                SessionConstants.PROCTOR_TIME_CONFLICT_FRIENDLY,
                SessionConstants.PROCTOR_TIME_CONFLICT + ": " + conflictingSessionPublicId);
    }
}
