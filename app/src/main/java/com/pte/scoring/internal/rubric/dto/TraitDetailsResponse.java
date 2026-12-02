package com.pte.scoring.internal.rubric.dto;

import java.util.List;

/**
 * One trait as the version describes it. {@code maxScore} is null for a per-word scale (Read Aloud Content), whose
 * maximum is the word count. {@code levels} are the version's texts, {@code pearsonLevels} the Score Guide's.
 * {@code scaleEditable} says whether a version may change the number of levels; {@code thresholdKind} is
 * {@code AZURE_SCORE} or {@code SEQUENCE_PERCENT} for a trait a formula bands (else {@code NONE}), with the version's
 * {@code thresholds} and the default {@code pearsonThresholds} of levels 1..N.
 */
public record TraitDetailsResponse(
        String key,
        String displayNameVi,
        String displayNameEn,
        Integer maxScore,
        boolean perWord,
        String source,
        int weight,
        List<LevelResponse> levels,
        int defaultWeight,
        List<LevelResponse> pearsonLevels,
        boolean scaleEditable,
        String thresholdKind,
        List<Integer> thresholds,
        List<Integer> pearsonThresholds) {
}
