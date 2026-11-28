package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.internal.repository.ExamAttemptRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sweeps for in-progress attempts past their deadline and auto-submits them. */
@Slf4j
@Component
public class AttemptDeadlineSweeper {

    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptDeadlinePolicy deadlinePolicy;
    private final AttemptAutoSubmitter autoSubmitter;
    private final Clock clock;

    public AttemptDeadlineSweeper(
            ExamAttemptRepository examAttemptRepository,
            AttemptDeadlinePolicy deadlinePolicy,
            AttemptAutoSubmitter autoSubmitter,
            Clock clock) {
        this.examAttemptRepository = examAttemptRepository;
        this.deadlinePolicy = deadlinePolicy;
        this.autoSubmitter = autoSubmitter;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${attempt.deadline.sweep-delay-ms:60000}")
    public void sweepOnSchedule() {
        sweepOverdueAttempts();
    }

    /** Finds and submits all attempts past their deadline. */
    public int sweepOverdueAttempts() {
        Instant now = clock.instant();
        Instant sweepThreshold = now.minus(deadlinePolicy.grace());

        int submitted = 0;
        for (var attemptId : examAttemptRepository.findInProgressIdsWithExamEndBefore(sweepThreshold)) {
            try {
                if (autoSubmitter.autoSubmitIfOverdue(attemptId)) {
                    submitted++;
                }
            } catch (RuntimeException exception) {
                // One attempt that cannot be submitted must not stop the sweep.
                log.warn("Unable to auto-submit attempt {}", attemptId, exception);
            }
        }
        return submitted;
    }
}
