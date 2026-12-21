package com.pte.scoring.internal.service.objective;

import com.pte.attempt.dto.response.SubmittedAnswerView;

import java.util.Map;
import java.util.UUID;

/** The rubric pin of an exam answer, read once per session while a caller scores a batch of answers. */
public final class ExamPins {

    private ExamPins() {
    }

    /** {@code pinsBySession} is the caller's per-batch memo; a null pin (the ACTIVE version) is remembered too. */
    public static UUID of(Map<UUID, UUID> pinsBySession, SubmittedAnswerView answer, ObjectiveScoringService scoring) {
        UUID session = answer.sessionPublicId();
        if (session == null) {
            return scoring.examPin(null, answer.examDefinitionPublicId());
        }
        if (!pinsBySession.containsKey(session)) {
            pinsBySession.put(session, scoring.examPin(session, answer.examDefinitionPublicId()));
        }
        return pinsBySession.get(session);
    }
}
