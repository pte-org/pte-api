package com.pte.session.internal.service.enrollment;

import com.pte.session.domain.ExamSession;
import com.pte.session.internal.exception.lifecycle.SessionClosedException;
import com.pte.session.internal.exception.lifecycle.SessionNotStartedException;

import java.time.Instant;

/** Tells a student why a session can't be entered: not started yet, or already over. */
public final class SessionEntryGate {

    private SessionEntryGate() {
    }

    public static void requireOpen(ExamSession session) {
        switch (session.getStatus()) {
            case OPEN -> {
            }
            case CLOSED, CANCELLED -> throw new SessionClosedException();
            default -> throw new SessionNotStartedException();
        }
    }

    /**
     * The persisted window bounds new attempts, including when the host forgets
     * to close; {@code closesAt} is exclusive. Opening early moves {@code opensAt}.
     */
    public static void requireWithinWindow(ExamSession session, Instant now) {
        if (now.isBefore(session.getOpensAt())) {
            throw new SessionNotStartedException();
        }
        if (!now.isBefore(session.getClosesAt())) {
            throw new SessionClosedException();
        }
    }
}
