package com.pte.itembank.internal.generation.pipeline;

import com.pte.itembank.internal.generation.constant.GenerationLiveConstants;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.ItemStage;
import com.pte.itembank.internal.generation.live.GenerationLiveFeed;
import com.pte.itembank.internal.generation.llm.LlmFailureType;
import com.pte.itembank.internal.generation.pipeline.checkpoint.ItemCheckpoint;
import com.pte.itembank.internal.generation.review.ReviewVerdict;

import java.util.LinkedHashMap;
import java.util.Map;

/** How the pipeline reads a failure and reports a review, and where a question taken up from a checkpoint stands. */
final class PipelineRules {

    private PipelineRules() {
    }

    /** Another round is tried only while its worst case still fits in the item's allowance. */
    static boolean canRewrite(GenerationCallBudget budget, int round, int maxRounds, int callsPerRound) {
        return round < maxRounds && budget.remaining() >= callsPerRound;
    }

    /** A draft broke the JSON shape or the task rules: the writer can fix that when told what was wrong. */
    static boolean isFixable(String code) {
        return QuestionGenerationConstants.GENERATION_SCHEMA_INVALID.equals(code)
                || QuestionGenerationConstants.GENERATION_VALIDATION_FAILED.equals(code);
    }

    /** The provider was down or answered nothing for a moment; a wrong key or a refused request stays an error. */
    static boolean isPassing(LlmFailureType type) {
        return type == LlmFailureType.UNAVAILABLE || type == LlmFailureType.EMPTY_RESPONSE;
    }

    static ItemOutcome outcomeFor(LlmFailureType type) {
        return switch (type) {
            case AUTH -> ItemOutcome.FAILED_PROVIDER_AUTH;
            case UNAVAILABLE -> ItemOutcome.FAILED_PROVIDER_UNAVAILABLE;
            default -> ItemOutcome.FAILED;
        };
    }

    /** The stage a question is in when it goes on after {@code done}. */
    static ItemStage stageAfter(ItemCheckpoint.Stage done) {
        return done == ItemCheckpoint.Stage.WRITTEN ? ItemStage.REVIEWING : ItemStage.RENDERING_MEDIA;
    }

    /** Tells the live view what the content reviewer said, with the note of every check that failed. */
    static void reportReview(GenerationLiveFeed liveFeed, JobClaim claim, int index, ReviewVerdict verdict) {
        Map<String, String> notes = new LinkedHashMap<>();
        if (verdict.checks() != null) {
            verdict.checks().forEach((check, result) -> {
                if (result != null && !result.ok() && result.note() != null) {
                    notes.put(check, result.note());
                }
            });
        }
        liveFeed.review(claim.jobPublicId(), index, GenerationLiveConstants.REVIEW_CONTENT, verdict.isPassed(),
                verdict.fixSuggestion(), notes);
    }
}
