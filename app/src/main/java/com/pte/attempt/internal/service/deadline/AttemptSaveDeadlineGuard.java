package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.dto.event.AttemptLateSyncRejectedEvent;
import com.pte.attempt.internal.exception.AttemptDeadlinePassedException;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Guards answer save operations against late submissions (past the deadline). */
@Component
public class AttemptSaveDeadlineGuard {

    private final AttemptDeadlinePolicy deadlinePolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AttemptSaveDeadlineGuard(
            AttemptDeadlinePolicy deadlinePolicy,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.deadlinePolicy = deadlinePolicy;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Validates that the attempt is within the deadline. If the attempt is past the deadline,
     * publishes a late-sync rejected event and throws AttemptDeadlinePassedException.
     * The event will be captured by a listener in its own transaction (REQUIRES_NEW).
     */
    public void requireWithinDeadline(ExamAttempt attempt) {
        if (deadlinePolicy.isPastDeadline(attempt)) {
            var event = new AttemptLateSyncRejectedEvent(
                    attempt.getPublicId(),
                    attempt.getSessionPublicId(),
                    attempt.getTenantId(),
                    attempt.getStudentPublicId(),
                    clock.instant());
            eventPublisher.publishEvent(event);
            throw new AttemptDeadlinePassedException();
        }
    }
}
