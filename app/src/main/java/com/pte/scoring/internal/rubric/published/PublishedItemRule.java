package com.pte.scoring.internal.rubric.published;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;

import java.util.List;

/**
 * How the ACTIVE rubric scores one trait-scored task type: each trait's maximum and whether a 0 on it zeroes the
 * item, the task type's own formula (null for the default one) and the rounding.
 */
public record PublishedItemRule(String taskType, List<Trait> traits, List<FormulaBlock> formula,
                                ScoreRounding rounding) {

    /** {@code max} is null for a trait scored per word, whose maximum is the passage's word count. */
    public record Trait(String key, Integer max, boolean gate) {
    }
}
