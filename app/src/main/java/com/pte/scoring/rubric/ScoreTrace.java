package com.pte.scoring.rubric;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;

import java.math.BigDecimal;
import java.util.List;

/**
 * How an item score was reached: the 0-100 item score, the value before rounding, the gate trait that zeroed the
 * item (null when no gate fired) and each trait's contribution.
 *
 * <p>{@code formula} is the task type's own formula when it is the one that was used, and null when the default one
 * was: Σ achieved / Σ maximum × 100. {@code rawPercent} is its result before rounding and before it is held within
 * 0-100. {@code rounding} is null only in a trace stored before 2026-12-13, which was rounded half-up.
 */
public record ScoreTrace(int itemScore, BigDecimal rawPercent, String gateTriggeredBy,
                         List<TraitContribution> contributions, List<FormulaBlock> formula, ScoreRounding rounding) {

    public ScoreTrace {
        contributions = List.copyOf(contributions);
        formula = formula == null ? null : List.copyOf(formula);
    }
}
