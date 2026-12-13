package com.pte.practice.internal.dto.response.mocktest;

import com.pte.reporting.ScoreRange;

import java.util.Map;

/**
 * Reference-only estimate of a full mock test, built from the item scores with the Score Template weights and the
 * ACTIVE skill score formula. A skill is null while none of its weighted task types has a score, and overall is null
 * unless all four skills have one. {@code skippedItemCount} items (skipped or never answered) count as zero;
 * {@code excludedItemCount} items could not be scored and are left out. {@code scales} holds the range of each score
 * ({@code overall}, {@code speaking}, ...), for display.
 */
public record PracticeEstimatedScoresResponse(
        Integer overall,
        Integer speaking,
        Integer writing,
        Integer reading,
        Integer listening,
        int skippedItemCount,
        int excludedItemCount,
        boolean pending,
        Map<String, ScoreRange> scales) {
}
