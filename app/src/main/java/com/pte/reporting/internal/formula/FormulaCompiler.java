package com.pte.reporting.internal.formula;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormula;

import java.util.List;
import java.util.Objects;

/** The only way from blocks to a {@link SkillFormula}. */
public final class FormulaCompiler {

    /** Either a usable {@code formula} with no errors, or no formula and at least one error. */
    public record Compilation(SkillFormula formula, List<FormulaError> errors) {

        public boolean valid() {
            return formula != null;
        }
    }

    private FormulaCompiler() {
    }

    public static Compilation compile(List<FormulaBlock> blocks, ScoreRounding rounding) {
        Objects.requireNonNull(rounding, "rounding");
        FormulaParser parser = new FormulaParser();
        FormulaExpression root = parser.parse(blocks);
        SkillFormula formula = root == null ? null : new CompiledSkillFormula(root, rounding);
        return new Compilation(formula, parser.errors());
    }
}
