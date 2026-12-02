package com.pte.scoring.rubric;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The editable numbers of one task type's rubric: a 0-10 weight per trait, the Form bands (null when the task has
 * no Form criterion), whether each gate trait is switched on, and the version of the Azure-to-Pearson score mapping.
 * A stored rubric version holds the full set, so a later change to the code defaults never changes it.
 *
 * <p>{@code levelTexts} (trait -> text of level 0..N) and {@code levelThresholds} (trait -> threshold of level 1..N)
 * hold only what a version changed from the catalog; an empty map means the catalog's texts and default thresholds.
 */
public record RubricParameters(Map<String, Integer> traitWeights, List<FormBand> formBands,
                               Map<String, Boolean> gateEnabled, String azureMappingVersion,
                               Map<String, List<String>> levelTexts, Map<String, List<Integer>> levelThresholds) {

    public RubricParameters {
        traitWeights = Map.copyOf(traitWeights);
        formBands = formBands == null ? null : List.copyOf(formBands);
        gateEnabled = Map.copyOf(gateEnabled);
        levelTexts = copyLists(levelTexts);
        levelThresholds = copyLists(levelThresholds);
    }

    /** Parameters that keep the catalog's level texts and thresholds. */
    public RubricParameters(Map<String, Integer> traitWeights, List<FormBand> formBands,
                            Map<String, Boolean> gateEnabled, String azureMappingVersion) {
        this(traitWeights, formBands, gateEnabled, azureMappingVersion, Map.of(), Map.of());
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
