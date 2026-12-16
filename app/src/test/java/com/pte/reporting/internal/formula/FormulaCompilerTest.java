package com.pte.reporting.internal.formula;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.FormulaError;
import com.pte.shared.formula.FormulaSyntaxConstants;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.pte.shared.formula.FormulaBlock.group;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.sum;
import static com.pte.shared.formula.FormulaBlock.variable;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.compile;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.seeded;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.term;
import static org.assertj.core.api.Assertions.assertThat;

class FormulaCompilerTest {

    @Test
    void theSeededFormulaReadsAsArranged() {
        assertThat(compile(seeded()).expression())
                .isEqualTo("10 + 80 * (SUM(w * avg / 100) / SUM(w))");
    }

    @Test
    void multiplicationBindsFirstAndEqualPrecedenceRunsLeftToRight() {
        assertThat(score(number("2"), operator("+"), number("3"), operator("*"), number("4"))).isEqualTo(14);
        assertThat(score(number("10"), operator("-"), number("4"), operator("-"), number("3"))).isEqualTo(3);
        assertThat(score(number("100"), operator("/"), number("5"), operator("/"), number("2"))).isEqualTo(10);
        assertThat(score(group(number("2"), operator("+"), number("3")), operator("*"), number("4"))).isEqualTo(20);
    }

    @Test
    void variablesAreOnlyAllowedInsideASum() {
        assertThat(errors(number("10"), operator("+"), variable("avg")))
                .containsExactly(new FormulaError("2", FormulaSyntaxConstants.FORMULA_VARIABLE_OUTSIDE_SUM));
        assertThat(errors(group(variable("w"))))
                .containsExactly(new FormulaError("0.0", FormulaSyntaxConstants.FORMULA_VARIABLE_OUTSIDE_SUM));
        assertThat(errors(sum(group(variable("w"))))).isEmpty();
    }

    @Test
    void aSumCannotHoldAnotherSumEvenThroughBrackets() {
        assertThat(errors(sum(group(sum(variable("w"))))))
                .containsExactly(new FormulaError("0.0.0", FormulaSyntaxConstants.FORMULA_NESTED_SUM));
        assertThat(errors(sum(variable("w")), operator("+"), sum(variable("avg")))).isEmpty();
    }

    @Test
    void operandsAndOperatorsMustAlternate() {
        assertThat(errors(operator("+"), number("1")))
                .containsExactly(new FormulaError("0", FormulaSyntaxConstants.FORMULA_OPERAND_EXPECTED));
        assertThat(errors(number("1"), number("2")))
                .containsExactly(new FormulaError("1", FormulaSyntaxConstants.FORMULA_OPERATOR_EXPECTED));
        assertThat(errors(number("1"), operator("+")))
                .containsExactly(new FormulaError("1", FormulaSyntaxConstants.FORMULA_OPERAND_EXPECTED));
    }

    @Test
    void emptyFormulaAndEmptyContainerAreRejected() {
        assertThat(FormulaCompiler.compile(List.of(), ScoreRounding.HALF_UP).errors())
                .containsExactly(new FormulaError("", FormulaSyntaxConstants.FORMULA_EMPTY));
        assertThat(FormulaCompiler.compile(null, ScoreRounding.HALF_UP).valid()).isFalse();
        assertThat(errors(group())).containsExactly(new FormulaError("0", FormulaSyntaxConstants.FORMULA_EMPTY));
    }

    @Test
    void numbersArePlainAndBounded() {
        for (String bad : new String[] {"-1", "+1", "1e3", "", "abc", "1.", "0.00001", "1234567890123"}) {
            assertThat(errors(number(bad))).as(bad)
                    .containsExactly(new FormulaError("0", FormulaSyntaxConstants.FORMULA_NUMBER_INVALID));
        }
        assertThat(errors(number("999999999999"))).isEmpty();
        assertThat(errors(number("0.5000"))).isEmpty();
    }

    @Test
    void blocksThatAreNotWhatTheyClaimAreRejected() {
        for (FormulaBlock bad : Arrays.asList(null, new FormulaBlock(null, "1", null), variable("x"),
                new FormulaBlock(FormulaBlock.Type.GROUP, "1", List.of(number("1"))),
                new FormulaBlock(FormulaBlock.Type.NUMBER, "1", List.of()))) {
            assertThat(FormulaCompiler.compile(Collections.singletonList(bad), ScoreRounding.HALF_UP).valid())
                    .as(String.valueOf(bad)).isFalse();
        }
        assertThat(errors(number("1"), operator("%"), number("2")))
                .containsExactly(new FormulaError("1", FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
    }

    @Test
    void nestingAndBlockCountAreLimited() {
        FormulaBlock fourDeep = group(group(group(group(number("1")))));
        assertThat(errors(fourDeep)).isEmpty();
        assertThat(errors(group(fourDeep)))
                .containsExactly(new FormulaError("0.0.0.0.0", FormulaSyntaxConstants.FORMULA_TOO_DEEP));

        List<FormulaBlock> long61 = new ArrayList<>(List.of(number("1")));
        while (long61.size() < FormulaSyntaxConstants.MAX_BLOCKS + 1) {
            long61.add(operator("+"));
            long61.add(number("1"));
        }
        assertThat(FormulaCompiler.compile(long61, ScoreRounding.HALF_UP).errors())
                .containsExactly(new FormulaError("", FormulaSyntaxConstants.FORMULA_TOO_MANY_BLOCKS));
    }

    private static int score(FormulaBlock... blocks) {
        return compile(List.of(blocks)).evaluate(List.of(term("RA", "1", "0"))).score();
    }

    private static List<FormulaError> errors(FormulaBlock... blocks) {
        return FormulaCompiler.compile(List.of(blocks), ScoreRounding.HALF_UP).errors();
    }
}
