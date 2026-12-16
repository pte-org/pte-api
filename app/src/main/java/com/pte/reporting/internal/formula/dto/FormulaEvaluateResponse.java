package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.FormulaResult;
import com.pte.shared.formula.ScoreRounding;

import java.util.List;

/**
 * Scores under the ACTIVE formula. A {@code null} score means there is not enough data. Each scale is for the weights
 * that were sent, and {@code sums} lists every sum of the formula term by term.
 */
public record FormulaEvaluateResponse(
        String expression,
        ScoreRounding rounding,
        List<Skill> skills,
        Overall overall) {

    public record Skill(String skill, Integer score, Integer scaleMin, Integer scaleMax,
                        List<FormulaResult.Sum> sums) {
    }

    public record Overall(Integer score, Integer scaleMin, Integer scaleMax) {
    }
}
