package com.pte.reporting.internal.formula;

import com.pte.reporting.SkillFormula;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.FormulaError;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.FormulaParser;
import com.pte.shared.formula.ScoreRounding;
import com.pte.shared.formula.FormulaVocabulary;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The only way from blocks to a {@link SkillFormula}. */
public final class FormulaCompiler {

    /** Either a usable {@code formula} with no errors, or no formula and at least one error. */
    public record Compilation(SkillFormula formula, List<FormulaError> errors) {

        public boolean valid() {
            return formula != null;
        }
    }

    private static final FormulaVocabulary VOCABULARY = new FormulaVocabulary(
            Set.of(FormulaConstants.VARIABLE_WEIGHT, FormulaConstants.VARIABLE_AVERAGE), true);

    private FormulaCompiler() {
    }

    public static Compilation compile(List<FormulaBlock> blocks, ScoreRounding rounding) {
        Objects.requireNonNull(rounding, "rounding");
        FormulaParser parser = new FormulaParser(VOCABULARY);
        FormulaExpression root = parser.parse(blocks);
        SkillFormula formula = root == null ? null : new CompiledSkillFormula(root, rounding);
        return new Compilation(formula, parser.errors());
    }
}
