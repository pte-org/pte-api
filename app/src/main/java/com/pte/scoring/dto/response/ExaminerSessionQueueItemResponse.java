package com.pte.scoring.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * One exam session in the Examiner queue, totalling this Examiner's assignments in it. {@code assignedAt} is the
 * earliest of them. {@code blockingReason} is set only when every assignment is blocked for that same reason.
 * Like the attempt row, it carries no student identity or score values.
 */
public record ExaminerSessionQueueItemResponse(
        UUID sessionPublicId,
        String sessionName,
        Instant assignedAt,
        long attemptCount,
        long pendingAttemptCount,
        long inProgressAttemptCount,
        long completedAttemptCount,
        long eligibleAnswerCount,
        long savedAnswerCount,
        String blockingReason) {
}
