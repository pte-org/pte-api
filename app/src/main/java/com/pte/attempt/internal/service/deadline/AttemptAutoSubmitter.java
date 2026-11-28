package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.internal.repository.AttemptAnswerRepository;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Auto-submits a single overdue attempt if it is still in progress and has not been updated
 * within the grace window.
 */
@Slf4j
@Component
public class AttemptAutoSubmitter {

    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final AttemptDeadlinePolicy deadlinePolicy;
    private final Clock clock;

    public AttemptAutoSubmitter(
            ExamAttemptRepository examAttemptRepository,
            AttemptAnswerRepository attemptAnswerRepository,
            AttemptDeadlinePolicy deadlinePolicy,
            Clock clock) {
        this.examAttemptRepository = examAttemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.deadlinePolicy = deadlinePolicy;
        this.clock = clock;
    }

    /**
     * Auto-submits the attempt if it is overdue and was last saved before the grace window.
     * Returns true if the attempt was submitted; false if it was not eligible.
     * Runs in its own transaction (REQUIRES_NEW) so the sweeper can continue on failure.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public boolean autoSubmitIfOverdue(Long attemptId) {
        var attempt = examAttemptRepository.findWithLockById(attemptId);
        if (attempt.isEmpty()) {
            return false;
        }

        var exam = attempt.get();

        // Skip if not in progress
        if (exam.getStatus() != AttemptStatus.IN_PROGRESS) {
            return false;
        }

        // Skip if not past deadline
        if (!deadlinePolicy.isPastDeadline(exam)) {
            return false;
        }

        // Skip if the last save is within the grace window
        var lastSaved = attemptAnswerRepository.findLastSavedAt(attemptId);
        if (lastSaved.isPresent()) {
            Instant graceDeadline = clock.instant().minus(deadlinePolicy.grace());
            if (lastSaved.get().isAfter(graceDeadline)) {
                // Last save was within grace, skip
                return false;
            }
        }

        // Submit the attempt
        exam.submit(clock.instant());
        examAttemptRepository.save(exam);
        return true;
    }
}
