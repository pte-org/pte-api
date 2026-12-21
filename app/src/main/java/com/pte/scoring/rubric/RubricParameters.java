package com.pte.scoring.rubric;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The editable numbers of one task type's rubric: the Form bands (null when the task has no Form criterion), whether
 * each gate trait is switched on, and the version of the Azure-to-Pearson score mapping.
 * A stored rubric version holds the full set, so a later change to the code defaults never changes it.
 *
 * <p>{@code levelTexts} (trait -> text of level 0..N) and {@code levelThresholds} (trait -> threshold of level 1..N)
 * hold only what a version changed from the catalog; an empty map means the catalog's texts and default thresholds.
 *
 * <p>{@code itemFormula} is the task type's own item score formula, or null for the default one;
 * {@code itemRounding} is how its result, or the default's, becomes the item score (HALF_UP unless chosen).
 *
 * <p>{@code objectiveRule} is an answer-key task type's own rule policy, or null for the catalog default
 * ({@link ObjectiveRulePolicy#DEFAULT}).
 */
public record RubricParameters(List<FormBand> formBands, Map<String, Boolean> gateEnabled, String azureMappingVersion,
                               Map<String, List<String>> levelTexts, Map<String, List<Integer>> levelThresholds,
                               List<FormulaBlock> itemFormula, ScoreRounding itemRounding,
                               ObjectiveRulePolicy objectiveRule) {

    public RubricParameters {
        formBands = formBands == null ? null : List.copyOf(formBands);
        gateEnabled = Map.copyOf(gateEnabled);
        levelTexts = copyLists(levelTexts);
        levelThresholds = copyLists(levelThresholds);
        itemFormula = itemFormula == null ? null : List.copyOf(itemFormula);
        itemRounding = itemRounding == null ? ScoreRounding.HALF_UP : itemRounding;
    }

    /** Parameters with the catalog's answer-key rule policy. */
    public RubricParameters(List<FormBand> formBands, Map<String, Boolean> gateEnabled, String azureMappingVersion,
                            Map<String, List<String>> levelTexts, Map<String, List<Integer>> levelThresholds,
                            List<FormulaBlock> itemFormula, ScoreRounding itemRounding) {
        this(formBands, gateEnabled, azureMappingVersion, levelTexts, levelThresholds, itemFormula, itemRounding,
                null);
    }

    /** Parameters scored with the default item formula, rounded half-up. */
    public RubricParameters(List<FormBand> formBands, Map<String, Boolean> gateEnabled, String azureMappingVersion,
                            Map<String, List<String>> levelTexts, Map<String, List<Integer>> levelThresholds) {
        this(formBands, gateEnabled, azureMappingVersion, levelTexts, levelThresholds, null, null);
    }

    /** Parameters that keep the catalog's level texts and thresholds. */
    public RubricParameters(List<FormBand> formBands, Map<String, Boolean> gateEnabled, String azureMappingVersion) {
        this(formBands, gateEnabled, azureMappingVersion, Map.of(), Map.of());
    }

    public RubricParameters withItemFormula(List<FormulaBlock> formula, ScoreRounding rounding) {
        return new RubricParameters(formBands, gateEnabled, azureMappingVersion, levelTexts, levelThresholds,
                formula, rounding, objectiveRule);
    }

    public RubricParameters withObjectiveRule(ObjectiveRulePolicy policy) {
        return new RubricParameters(formBands, gateEnabled, azureMappingVersion, levelTexts, levelThresholds,
                itemFormula, itemRounding, policy);
    }

    private static <T> Map<String, List<T>> copyLists(Map<String, List<T>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, List<T>> copied = new LinkedHashMap<>();
        source.forEach((key, values) -> copied.put(key, List.copyOf(values)));
        return java.util.Collections.unmodifiableMap(copied);
    }
}
