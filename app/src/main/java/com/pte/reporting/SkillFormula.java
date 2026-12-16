package com.pte.reporting;

import com.pte.shared.formula.ScoreRounding;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * The formula that turns task-type averages into a skill score, built by the platform from blocks. This is the only
 * place a skill or Overall score is computed; reports, the simulator and practice estimates all go through it.
 */
public interface SkillFormula {

    /** The formula as text, such as {@code 10 + 80 * (SUM(w * avg / 100) / SUM(w))}. */
    String expression();

    ScoreRounding rounding();

    /** One skill's score over its task types; an empty list is insufficient data and the formula is not run. */
    FormulaResult evaluate(List<FormulaTerm> terms);

    /**
     * Overall: the mean of the skill results before rounding, then rounded once. Insufficient data when any of them
     * is, or when there is none; the caller decides which skills must be present.
     */
    FormulaResult overall(List<FormulaResult> skills);

    /**
     * The scores reached when every task type has the same average, from 0 to 100 in whole steps. Each element of
     * {@code skillWeights} is one skill's task-type weights; several elements give the range of their mean, which is
     * Overall. Empty when no step gives a score.
     */
    Optional<ScoreRange> displayRange(List<List<BigDecimal>> skillWeights);
}
