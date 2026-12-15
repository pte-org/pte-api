package com.pte.scoring.internal.rubric.dto;

import com.pte.shared.formula.FormulaError;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * {@code errors} are what is wrong with the blocks themselves; {@code violations} are trait points the formula cannot
 * be used for, one example of each kind. {@code minValue} and {@code maxValue} are the lowest and highest results
 * before rounding, null when the formula does not parse. {@code sample} is the score of the points that were asked
 * about, null when none were, the formula does not parse or the points do not fit the task type.
 */
public record ItemFormulaCheckResponse(boolean valid, List<FormulaError> errors, List<Violation> violations,
                                       BigDecimal minValue, BigDecimal maxValue, String expression,
                                       SampleScore sample) {

    public ItemFormulaCheckResponse(boolean valid, List<FormulaError> errors, List<Violation> violations,
                                    BigDecimal minValue, BigDecimal maxValue, String expression) {
        this(valid, errors, violations, minValue, maxValue, expression, null);
    }

    public ItemFormulaCheckResponse withSample(SampleScore score) {
        return new ItemFormulaCheckResponse(valid, errors, violations, minValue, maxValue, expression, score);
    }

    public record Violation(String code, Map<String, Integer> traitScores, Integer wordCount) {
    }

    /** {@code gate} is the trait whose 0 zeroed the item, null when the formula was used. */
    public record SampleScore(int itemScore, String gate) {
    }
}
