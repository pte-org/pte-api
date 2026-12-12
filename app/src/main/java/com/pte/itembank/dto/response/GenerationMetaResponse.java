package com.pte.itembank.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/**
 * Public DTO: parsed generation_meta JSONB column.
 * Includes generator/reviewer models, prompt version, topic, review result, and metrics.
 * Exposed only to authoring callers; stripped for non-authoring contexts.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GenerationMetaResponse(
    int schema,
    String jobPublicId,
    Map<String, String> model,
    String promptVersion,
    String topic,
    int attempts,
    ReviewVerdictResponse review,
    GenerationMetricsResponse metrics,
    List<String> keyPoints,
    GenerationMediaResponse media,
    boolean editedByHuman) {

    public record GenerationMetricsResponse(
        int words,
        double avgSentenceLength,
        double fleschKincaid) {
    }

    /** Audio has voice, speed and length; a dialogue has no single speed and a chart has none: each may be null. */
    public record GenerationMediaResponse(
        String voice,
        Double speed,
        Double durationSec,
        String chartType) {
    }

    public record ReviewVerdictResponse(
        String verdict,
        Map<String, CheckResultResponse> checks,
        String fixSuggestion,
        /** The task prompt's requirements judged as checks, check key to text; empty for older questions. */
        Map<String, String> requirements,
        /** True when the reviewer prompt had no criteria, so the question was kept without a review. */
        boolean skipped) {
    }

    public record CheckResultResponse(
        boolean ok,
        String note,
        String estimated,
        /** False for a criterion the reviewer could not judge. */
        boolean applicable) {
    }
}
