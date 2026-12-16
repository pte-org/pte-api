package com.pte.session.internal.service;

import com.pte.session.domain.ExamSession;
import com.pte.session.internal.repository.ExamSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Reads the rubric version an exam was pinned to when its paper was generated. */
@Service
public class SessionRubricPinQuery {

    private final ExamSessionRepository sessions;

    public SessionRubricPinQuery(ExamSessionRepository sessions) {
        this.sessions = sessions;
    }

    /** Empty for an unknown session and for one made before the pin existed, so the caller uses its own fallback. */
    @Transactional(readOnly = true)
    public Optional<UUID> rubricVersionOf(UUID sessionPublicId) {
        if (sessionPublicId == null) {
            return Optional.empty();
        }
        return sessions.findByPublicId(sessionPublicId).map(ExamSession::getRubricVersionPublicId);
    }
}
