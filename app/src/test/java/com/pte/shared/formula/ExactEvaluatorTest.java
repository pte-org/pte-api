package com.pte.shared.formula;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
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
        assertThat(value.round(ScoreRounding.HALF_DOWN)).isEqualTo(BigInteger.ONE);
    }

    /** 100 × a ÷ b with a = 5 and b = 8 is exactly 62.5. */
    @ParameterizedTest
    @CsvSource({"HALF_UP, 63", "HALF_DOWN, 62"})
    void aValueOnTheHalfIsRoundedByTheChosenMode(ScoreRounding rounding, int expected) {
        Fraction value = evaluate(Map.of("a", 5, "b", 8),
                number("100"), operator("*"), variable("a"), operator("/"), variable("b")).orElseThrow();
        assertThat(value.toDecimal(MathContext.DECIMAL64)).isEqualByComparingTo("62.5");
        assertThat(value.round(rounding)).isEqualTo(BigInteger.valueOf(expected));
    }

    /** Only an exact half tells the two apart; a negative half goes toward zero with half down, away with half up. */
    @ParameterizedTest
    @CsvSource({"2.4, 2, 2", "2.5, 3, 2", "2.6, 3, 3", "-2.5, -3, -2"})
    void halfUpAndHalfDownDifferOnlyOnAnExactHalf(String decimal, int halfUp, int halfDown) {
        Fraction value = Fraction.of(new BigDecimal(decimal));
        assertThat(value.round(ScoreRounding.HALF_UP)).isEqualTo(BigInteger.valueOf(halfUp));
        assertThat(value.round(ScoreRounding.HALF_DOWN)).isEqualTo(BigInteger.valueOf(halfDown));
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
