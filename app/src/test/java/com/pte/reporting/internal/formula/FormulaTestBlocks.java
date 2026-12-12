package com.pte.reporting.internal.formula;

import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormula;

import java.math.BigDecimal;
import java.util.List;

import static com.pte.reporting.internal.formula.FormulaBlock.group;
import static com.pte.reporting.internal.formula.FormulaBlock.number;
import static com.pte.reporting.internal.formula.FormulaBlock.operator;
import static com.pte.reporting.internal.formula.FormulaBlock.sum;
import static com.pte.reporting.internal.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;

/** Block lists shared by the formula tests. */
final class FormulaTestBlocks {

    private FormulaTestBlocks() {
    }

    /** {@code SUM(w * avg / 100) / SUM(w)}: the weighted share of correct work, 0 to 1. */
    static FormulaBlock ratio() {
        return group(sum(variable("w"), operator("*"), variable("avg"), operator("/"), number("100")),
                operator("/"), sum(variable("w")));
    }

    /** The formula seeded as version 1. */
    static List<FormulaBlock> seeded() {
        return List.of(number("10"), operator("+"), number("80"), operator("*"), ratio());
    }

    static SkillFormula compile(List<FormulaBlock> blocks) {
        return compile(blocks, ScoreRounding.HALF_UP);
    }

    static SkillFormula compile(List<FormulaBlock> blocks, ScoreRounding rounding) {
        FormulaCompiler.Compilation compilation = FormulaCompiler.compile(blocks, rounding);
        assertThat(compilation.errors()).isEmpty();
        return compilation.formula();
    }

    static FormulaTerm term(String taskType, String weight, String average) {
        return new FormulaTerm(taskType, new BigDecimal(weight), new BigDecimal(average));
    }
}
