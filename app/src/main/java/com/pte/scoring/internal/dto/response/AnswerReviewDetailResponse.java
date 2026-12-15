package com.pte.scoring.internal.dto.response;

import com.pte.scoring.dto.response.AiScoreDetailResponse;
import com.pte.scoring.dto.response.ExaminerRubricResponse;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Full review detail for one answer — host's primary interface for inspecting what a student answered.
 * {@code ai} is the AI side (criteria, feedback, transcript); null for an answer with none. {@code unscored}
 * marks a task type the exam never scores: its status stays {@code PENDING} but nothing is awaited.
 * {@code rubric} is the rubric version the AI scored against and {@code aiTraitScores} the band it chose per trait,
 * so the host reads why the AI gave its score; null and empty when the AI left no rubric trait scores.
 */
public record AnswerReviewDetailResponse(UUID answerPublicId, UUID attemptPublicId, UUID sessionPublicId,
                                          String taskType, String status, Integer rawScore, Integer teacherScore,
                                          Instant createdAt, DecodedAnswerPayload payload,
                                          AiScoreDetailResponse ai, boolean unscored,
                                          ExaminerRubricResponse rubric, Map<String, Integer> aiTraitScores) {
}
