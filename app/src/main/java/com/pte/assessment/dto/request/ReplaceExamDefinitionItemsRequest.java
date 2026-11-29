package com.pte.assessment.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Replaces a DRAFT template's name + full item list in one call — no partial/incremental item edits (FR-02).
 * {@code readingSeconds} and {@code listeningSeconds} are the times of those whole parts; a value left out keeps the
 * template's current one.
 */
public record ReplaceExamDefinitionItemsRequest(
        @NotBlank String name,
        @NotNull @Valid List<ExamDefinitionItemRequest> items,
        String templatePolicy,
        @Min(60) Integer readingSeconds,
        @Min(60) Integer listeningSeconds) {

    public ReplaceExamDefinitionItemsRequest(String name, List<ExamDefinitionItemRequest> items) {
        this(name, items, null, null, null);
    }

    public ReplaceExamDefinitionItemsRequest(String name, List<ExamDefinitionItemRequest> items,
            String templatePolicy) {
        this(name, items, templatePolicy, null, null);
    }
}
