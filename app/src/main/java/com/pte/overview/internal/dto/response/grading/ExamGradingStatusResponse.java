package com.pte.overview.internal.dto.response.grading;

import java.util.UUID;

/**
 * One exam that still has grading or publishing work. {@code stage} is the most urgent kind of work; the counts and
 * {@code awaitingFinalisation} tell every kind it has, so a filter for one kind finds the exam even when a more
 * urgent kind decides its stage.
 */
public record ExamGradingStatusResponse(UUID sessionPublicId, ExamGradingStage stage, long failedAnswers,
        long scoringAnswers, boolean awaitingFinalisation, long unpublishedResults) {
}
