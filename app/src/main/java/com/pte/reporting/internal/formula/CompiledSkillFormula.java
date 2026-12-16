package com.pte.reporting.internal.formula;

import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.ScoreRounding;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A formula that passed {@link FormulaCompiler}. Immutable and safe to share. */
final class CompiledSkillFormula implements SkillFormula {

    private static final MathContext MATH = MathContext.DECIMAL64;
    private static final BigDecimal LARGEST_SCORE = BigDecimal.valueOf(Integer.MAX_VALUE);

    private final FormulaExpression root;
    private final ScoreRounding rounding;

    CompiledSkillFormula(FormulaExpression root, ScoreRounding rounding) {
        this.root = root;
        this.rounding = rounding;
    }

    @Override
    public String expression() {
        return root.text();
    }

    @Override
    public ScoreRounding rounding() {
        return rounding;
    }

    @Override
    public FormulaResult evaluate(List<FormulaTerm> terms) {
        if (terms == null || terms.isEmpty()) {
            return FormulaResult.insufficient(List.of());
        }
        FormulaEvaluator evaluator = new FormulaEvaluator(terms);
        BigDecimal raw = evaluator.value(root);
        return result(raw, evaluator.sums());
    }

    @Override
    public FormulaResult overall(List<FormulaResult> skills) {
        if (skills == null || skills.isEmpty() || !skills.stream().allMatch(FormulaResult::sufficientData)) {
            return FormulaResult.insufficient(List.of());
        }
        BigDecimal total = skills.stream().map(FormulaResult::raw).reduce(BigDecimal.ZERO, BigDecimal::add);
        return result(total.divide(BigDecimal.valueOf(skills.size()), MATH), List.of());
    }

    @Override
    public Optional<ScoreRange> displayRange(List<List<BigDecimal>> skillWeights) {
        Integer min = null;
        Integer max = null;
        for (int step = 0; step <= FormulaConstants.DISPLAY_RANGE_STEPS; step++) {
            Integer score = overall(uniform(skillWeights, BigDecimal.valueOf(step))).score();
            if (score != null) {
                min = min == null ? score : Math.min(min, score);
                max = max == null ? score : Math.max(max, score);
            }
        }
        return min == null ? Optional.empty() : Optional.of(new ScoreRange(min, max));
    }

    private List<FormulaResult> uniform(List<List<BigDecimal>> skillWeights, BigDecimal average) {
        List<FormulaResult> results = new ArrayList<>(skillWeights.size());
        for (List<BigDecimal> weights : skillWeights) {
            List<FormulaTerm> terms = new ArrayList<>(weights.size());
            for (BigDecimal weight : weights) {
                terms.add(new FormulaTerm(String.valueOf(terms.size()), weight, average));
            }
            results.add(evaluate(terms));
        }
        return results;
    }

    private FormulaResult result(BigDecimal raw, List<FormulaResult.Sum> sums) {
        // A value that does not fit a whole number is insufficient data rather than a silently wrapped one.
        if (raw == null || raw.abs().compareTo(LARGEST_SCORE) >= 0) {
            return FormulaResult.insufficient(sums);
        }
        return new FormulaResult(raw, raw.setScale(0, rounding.mode()).intValueExact(), sums);
    }
}
