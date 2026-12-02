package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.rubric.LevelRules;
import com.pte.scoring.rubric.LevelRules.ThresholdKind;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.TaskRubric;
import com.pte.scoring.rubric.TraitDefinition;
import com.pte.scoring.rubric.TraitScale;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The level rules of one task type in a stored version: the scale each trait may have ({@link LevelRules}), level
 * texts that name every level of that scale, and thresholds only where a formula bands the trait. A version that
 * changes nothing passes with the catalog's scales, so every version stored before these rules stays valid.
 */
final class LevelParametersValidator {

    private LevelParametersValidator() {
    }

    /** The scales the task's traits must have in a version with these parameters, in trait order. */
    static Map<String, TraitScale> expectedScales(TaskRubric task, RubricParameters parameters) {
        Map<String, TraitScale> scales = new LinkedHashMap<>();
        for (TraitDefinition trait : task.traits()) {
            scales.put(trait.key(), LevelRules.scaleOf(task, parameters, trait));
        }
        return scales;
    }

    static void validate(TaskRubric task, RubricParameters parameters, Map<String, TraitScale> storedScales) {
        parameters.levelThresholds().forEach((key, thresholds) -> validateThresholds(task, trait(task, key),
                thresholds));
        parameters.levelTexts().forEach((key, texts) -> validateTexts(task, trait(task, key), texts));
        // A scale the level rules do not give (a fixed trait rescaled, or texts that do not match) keeps the code
        // every earlier version of this check returned.
        if (!expectedScales(task, parameters).equals(storedScales)) {
            throw invalid(RubricConstants.RUBRIC_PARAMETERS_STRUCTURE_MISMATCH);
        }
        for (TraitDefinition trait : task.traits()) {
            TraitScale scale = LevelRules.scaleOf(task, parameters, trait);
            List<String> texts = parameters.levelTexts().get(trait.key());
            int levels = scale.isPerWord() ? trait.levels().size() : scale.fixedMax() + 1;
            if (texts == null ? levels != trait.levels().size() : texts.size() != levels) {
                throw invalid(RubricConstants.RUBRIC_LEVEL_TEXTS_INVALID);
            }
        }
    }

    private static TraitDefinition trait(TaskRubric task, String key) {
        return task.trait(key).orElseThrow(() -> invalid(RubricConstants.RUBRIC_TRAIT_UNKNOWN));
    }

    /** Non-blank texts within the length limit; the 2-11 bound only where the number of levels may change. */
    private static void validateTexts(TaskRubric task, TraitDefinition trait, List<String> texts) {
        boolean countOutOfBounds = LevelRules.countEditable(task, trait)
                && (texts.size() < RubricConstants.MIN_LEVEL_COUNT || texts.size() > RubricConstants.MAX_LEVEL_COUNT);
        if (countOutOfBounds || texts.stream().anyMatch(text -> text == null || text.isBlank()
                        || text.length() > RubricConstants.MAX_LEVEL_TEXT_LENGTH)) {
            throw invalid(RubricConstants.RUBRIC_LEVEL_TEXTS_INVALID);
        }
    }

    /**
     * Azure: strictly ascending minimum scores. Repeat Sentence: ascending minimum shares, level 1 may be 0 ("at least
     * one word"); a level above it must ask for more. Both 0-100, one per level above 0.
     */
    private static void validateThresholds(TaskRubric task, TraitDefinition trait, List<Integer> thresholds) {
        ThresholdKind kind = LevelRules.thresholdKind(task, trait);
        if (kind == ThresholdKind.NONE || thresholds.size() < RubricConstants.MIN_LEVEL_COUNT - 1
                || thresholds.size() > RubricConstants.MAX_LEVEL_COUNT - 1) {
            throw invalid(RubricConstants.RUBRIC_LEVEL_THRESHOLDS_INVALID);
        }
        for (int index = 0; index < thresholds.size(); index++) {
            int value = thresholds.get(index);
            boolean ascending = index == 0 || value > thresholds.get(index - 1);
            if (value < 0 || value > RubricConstants.MAX_LEVEL_THRESHOLD || !ascending) {
                throw invalid(RubricConstants.RUBRIC_LEVEL_THRESHOLDS_INVALID);
            }
        }
    }

    private static RubricVersionException invalid(String code) {
        return new RubricVersionException(HttpStatus.BAD_REQUEST, code);
    }
}
