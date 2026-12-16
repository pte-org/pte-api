package com.pte.shared.formula;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigInteger;
import java.math.MathContext;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.pte.shared.formula.FormulaBlock.group;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;

class ExactEvaluatorTest {

    private static final FormulaVocabulary FLAT = new FormulaVocabulary(Set.of("a", "b"), false);

    private static Optional<Fraction> evaluate(Map<String, Integer> values, FormulaBlock... blocks) {
        return ExactEvaluator.evaluate(new FormulaParser(FLAT).parse(List.of(blocks)), values);
    }

    @Test
    void aThirdTimesThreeIsExactlyOne() {
        Fraction value = evaluate(Map.of(), number("1"), operator("/"), number("3"), operator("*"), number("3"))
                .orElseThrow();
        assertThat(value).isEqualTo(Fraction.of(1));
        assertThat(value.round(ScoreRounding.FLOOR)).isEqualTo(BigInteger.ONE);
    }

    /** 100 × a ÷ b with a = 5 and b = 8 is exactly 62.5. */
    @ParameterizedTest
    @CsvSource({"HALF_UP, 63", "HALF_EVEN, 62", "FLOOR, 62", "CEILING, 63"})
    void aValueOnTheHalfIsRoundedByTheChosenMode(ScoreRounding rounding, int expected) {
        Fraction value = evaluate(Map.of("a", 5, "b", 8),
                number("100"), operator("*"), variable("a"), operator("/"), variable("b")).orElseThrow();
        assertThat(value.toDecimal(MathContext.DECIMAL64)).isEqualByComparingTo("62.5");
        assertThat(value.round(rounding)).isEqualTo(BigInteger.valueOf(expected));
    }

    @Test
    void decimalsAndSubtractionStayExact() {
        assertThat(evaluate(Map.of(), number("0.1"), operator("+"), number("0.2"), operator("-"), number("0.3")))
                .contains(Fraction.of(0));
        assertThat(evaluate(Map.of(), number("100"), operator("*"), group(number("0"), operator("-"), number("1"))))
                .contains(Fraction.of(-100));
    }

    @Test
    void aDivisionByZeroAnywhereLeavesNoValue() {
        assertThat(evaluate(Map.of("a", 1, "b", 0), variable("a"), operator("/"), variable("b"))).isEmpty();
        assertThat(evaluate(Map.of("a", 1, "b", 0),
                number("0"), operator("*"), group(variable("a"), operator("/"), variable("b")))).isEmpty();
    }
}
