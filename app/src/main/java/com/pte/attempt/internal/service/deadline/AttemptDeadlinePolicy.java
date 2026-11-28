package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.constant.AttemptConstants;
import com.pte.billing.BillingSettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Computes attempt submission deadlines based on exam end time and configurable grace period. */
@Component
public class AttemptDeadlinePolicy {

    private final BillingSettingsService billingSettingsService;
    private final Clock clock;

    public AttemptDeadlinePolicy(BillingSettingsService billingSettingsService, Clock clock) {
        this.billingSettingsService = billingSettingsService;
        this.clock = clock;
    }

    /** Grace after the exam end time, read from the platform setting on every call so an admin change applies at once. */
    public Duration grace() {
        return Duration.ofSeconds(
                billingSettingsService.examAnswerGraceSeconds(AttemptConstants.DEFAULT_EXAM_ANSWER_GRACE_SECONDS));
    }

    /**
     * Calculates the absolute deadline for the attempt. If the attempt has no exam end time, returns empty.
     * Deadline = examEndTime + grace period.
     */
    public Optional<Instant> deadline(ExamAttempt attempt) {
        if (attempt.getExamEndTime() == null) {
            return Optional.empty();
        }
        return Optional.of(attempt.getExamEndTime().plus(grace()));
    }

    /**
     * Checks if the attempt is past its deadline (strictly after examEndTime + grace).
     * If no deadline exists, returns false.
     */
    public boolean isPastDeadline(ExamAttempt attempt) {
        return deadline(attempt)
                .map(deadline -> clock.instant().isAfter(deadline))
                .orElse(false);
    }
}
