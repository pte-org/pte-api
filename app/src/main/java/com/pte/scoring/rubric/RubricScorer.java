package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.FormulaParser;
import com.pte.shared.formula.Fraction;
import com.pte.shared.formula.ScoreRounding;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The only function that turns trait scores into an item score. Order: validate every trait (present, known,
 * integer within its scale; never clamped), apply the gates (Score Guide p.8: Content or Form 0 means no points for
 * the response), then the task type's formula, or {@code Σ achieved / Σ maximum × 100} when it has none, rounded the
 * way the version says (half-up unless chosen).
 *
 * <p>A formula is checked before a version is stored, but not every combination can be tried. So scoring never fails
 * because of one: a division by zero falls back to the default formula, and a result outside 0-100 is held at the end
 * it passed.
 */
public final class RubricScorer {

    private static final MathContext MATH = MathContext.DECIMAL128;

    private RubricScorer() {
    }

    public static ScoreTrace score(EffectiveRubric rubric, TraitScoreSet scores) {
        TaskRubric task = rubric.task();
        if (task.isObjective()) {
            throw new RubricScoreException(RubricConstants.RUBRIC_TASK_TYPE_NOT_TRAIT_SCORED);
        }
        rejectUnknownTraits(task, scores);
        List<TraitContribution> contributions = new ArrayList<>();
        String gate = null;
        for (TraitDefinition trait : task.traits()) {
            TraitContribution contribution = contributionOf(rubric, trait, scores);
            contributions.add(contribution);
            if (gate == null && contribution.achieved() == 0 && rubric.isGateEnabled(trait.key())) {
                gate = trait.key();
            }
        }
        ScoreRounding rounding = rubric.parameters().itemRounding();
        if (gate != null) {
            return new ScoreTrace(0, BigDecimal.ZERO, gate, contributions, null, rounding);
        }
        List<FormulaBlock> formula = rubric.parameters().itemFormula();
        Optional<Fraction> own = ownValue(task, formula, contributions);
        Fraction value = own.orElseGet(() -> ItemFormula.defaultValue(contributions));
        return new ScoreTrace(itemScore(value, rounding), value.toDecimal(MATH), null, contributions,
                own.isPresent() ? formula : null, rounding);
    }

    /** Empty when the task type has no formula, or this one gives no value for these points. */
    private static Optional<Fraction> ownValue(TaskRubric task, List<FormulaBlock> formula,
                                               List<TraitContribution> contributions) {
        if (formula == null) {
            return Optional.empty();
        }
        FormulaExpression expression = new FormulaParser(ItemFormula.vocabulary(task)).parse(formula);
        return expression == null ? Optional.empty() : ItemFormula.value(expression, contributions);
    }

    private static int itemScore(Fraction value, ScoreRounding rounding) {
        return value.round(rounding).max(BigInteger.ZERO)
                .min(BigInteger.valueOf(RubricConstants.MAX_ITEM_SCORE)).intValueExact();
    }

    private static void rejectUnknownTraits(TaskRubric task, TraitScoreSet scores) {
        for (String key : scores.scores().keySet()) {
            if (task.trait(key).isEmpty()) {
                throw new RubricScoreException(RubricConstants.RUBRIC_TRAIT_UNKNOWN);
            }
        }
    }

    private static TraitContribution contributionOf(EffectiveRubric rubric, TraitDefinition trait,
                                                    TraitScoreSet scores) {
        Integer achieved = scores.scores().get(trait.key());
        if (achieved == null) {
            throw new RubricScoreException(RubricConstants.RUBRIC_TRAIT_MISSING);
        }
        int max = rubric.maxOf(trait, scores.wordCount());
        if (achieved < 0 || achieved > max) {
            throw new RubricScoreException(RubricConstants.RUBRIC_TRAIT_OUT_OF_RANGE);
        }
        return new TraitContribution(trait.key(), achieved, max);
    }
}
