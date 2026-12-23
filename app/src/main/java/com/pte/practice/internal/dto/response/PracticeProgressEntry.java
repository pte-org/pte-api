package com.pte.practice.internal.dto.response;

import com.pte.practice.internal.domain.enums.PracticeProgressStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.reporting.ScoreRange;

import java.time.Instant;
import java.util.UUID;

/** Student-owned history row; it intentionally contains no organization data. */
public record PracticeProgressEntry(
        UUID sessionPublicId,
        String productCode,
        String title,
        PracticeProgressStatus status,
        PracticeSessionStatus sessionStatus,
        Instant startedAt,
        Instant completedAt,
        Instant lastActivityAt,
        int answeredItemCount,
        int draftItemCount,
        int skippedItemCount,
        int totalItemCount,
        int lowConfidenceCount,
        int mediumConfidenceCount,
        int highConfidenceCount,
        /** Mean score (0-100) of the session's scored answers; null while none is scored. */
        Double score,
        /** TASK, SKILL or MOCK_TEST; sessions before V4 read as TASK. */
        String kind,
        String skillCode,
        /** The task type when the session covers exactly one; null otherwise. */
        String taskCode,
        /** Answered speaking/writing items the student has not asked the AI to score yet. */
        int unscoredAiCount,
        /** Items queued or being scored by the AI. */
        int scoringCount,
        /** Items whose AI scoring failed, whether or not they can be retried. */
        int scoringFailedCount,
        /** Estimated overall score (active skill formula) of a completed mock test; null for any other session. */
        Integer estimatedOverall,
        /** The range {@code estimatedOverall} is on; null when there is no estimate. */
        ScoreRange estimatedScale,
        /** The failed items the student can still send to the AI again. */
        int retryableFailedCount,
        /** TIMED or UNTIMED; sessions before V3 read as UNTIMED. */
        String timingMode) {
}
