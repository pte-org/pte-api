package com.pte.assessment.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Replaces a DRAFT template's name + full item list in one call — no partial/incremental item edits (FR-02).
 * {@code readingSeconds} and {@code listeningSeconds} are the times of those whole parts; a value left out keeps the
 * template's current one. {@code cefrTargets}, when given, replaces the template's CEFR mix; left out, the mix is kept.
 */
public record ReplaceExamDefinitionItemsRequest(
        @NotBlank String name,
        @NotNull @Valid List<ExamDefinitionItemRequest> items,
        String templatePolicy,
        @Min(60) Integer readingSeconds,
        @Min(60) Integer listeningSeconds,
        @Valid List<UpdateCefrTargetsRequest.Target> cefrTargets) {

    public ReplaceExamDefinitionItemsRequest(String name, List<ExamDefinitionItemRequest> items) {
        this(name, items, null, null, null, null);
    }

    public ReplaceExamDefinitionItemsRequest(String name, List<ExamDefinitionItemRequest> items,
            String templatePolicy) {
        this(name, items, templatePolicy, null, null, null);
    }

    public ReplaceExamDefinitionItemsRequest(String name, List<ExamDefinitionItemRequest> items,
            String templatePolicy, Integer readingSeconds, Integer listeningSeconds) {
        this(name, items, templatePolicy, readingSeconds, listeningSeconds, null);
    }
}
