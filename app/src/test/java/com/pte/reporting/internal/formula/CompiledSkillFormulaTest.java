package com.pte.reporting.internal.formula;

import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormula;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.pte.reporting.internal.formula.FormulaBlock.group;
import static com.pte.reporting.internal.formula.FormulaBlock.number;
import static com.pte.reporting.internal.formula.FormulaBlock.operator;
import static com.pte.reporting.internal.formula.FormulaBlock.sum;
import static com.pte.reporting.internal.formula.FormulaBlock.variable;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.compile;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.ratio;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.seeded;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.term;
import static org.assertj.core.api.Assertions.assertThat;

class CompiledSkillFormulaTest {

    private static final List<List<BigDecimal>> ONE_SKILL =
            List.of(List.of(BigDecimal.valueOf(60), BigDecimal.valueOf(40)));

    @Test
    void theSeededFormulaGivesExactlyTheScoresOfTheOldHardCodedOne() {
        SkillFormula seeded = compile(seeded());
        Random random = new Random(20261212L);
        for (int run = 0; run < 5_000; run++) {
            List<FormulaTerm> terms = new ArrayList<>();
            for (int type = 0; type <= random.nextInt(8); type++) {
                BigDecimal weight = BigDecimal.valueOf(1 + random.nextInt(10_000), 2);
                BigDecimal average = BigDecimal.valueOf(random.nextInt(701))
                        .divide(BigDecimal.valueOf(1 + random.nextInt(7)), MathContext.DECIMAL64)
                        .min(BigDecimal.valueOf(100));
                terms.add(new FormulaTerm("T" + type, weight, average));
            }
            FormulaResult result = seeded.evaluate(terms);
            BigDecimal expected = legacyScaled(terms);
            assertThat(result.raw()).isEqualByComparingTo(expected);
            assertThat(result.score()).isEqualTo(expected.setScale(0, RoundingMode.HALF_UP).intValue());
        }
    }

    @Test
    void anExactHalfRoundsPerTheChosenRounding() {
        // average 55.625 -> 10 + 80 * 0.55625 = 54.5 exactly
        List<FormulaTerm> terms = List.of(term("RA", "100", "55.625"));

        assertThat(compile(seeded(), ScoreRounding.HALF_UP).evaluate(terms).score()).isEqualTo(55);
        assertThat(compile(seeded(), ScoreRounding.HALF_EVEN).evaluate(terms).score()).isEqualTo(54);
        assertThat(compile(seeded(), ScoreRounding.FLOOR).evaluate(terms).score()).isEqualTo(54);
        assertThat(compile(seeded(), ScoreRounding.CEILING).evaluate(terms).score()).isEqualTo(55);
    }

    @Test
    void theTraceHoldsEverySumWithItsTerms() {
        FormulaResult result = compile(seeded()).evaluate(List.of(term("RA", "60", "70"), term("RS", "40", "40")));

        assertThat(result.score()).isEqualTo(56);
        assertThat(result.sums()).extracting(FormulaResult.Sum::expression).containsExactly("w * avg / 100", "w");
        assertThat(result.sums().get(0).total()).isEqualByComparingTo("58");
        assertThat(result.sums().get(0).values()).extracting(FormulaResult.SumValue::taskType)
                .containsExactly("RA", "RS");
        assertThat(result.sums().get(1).total()).isEqualByComparingTo("100");
    }

    @Test
    void nothingToSumOverOrADivisionByZeroIsInsufficientData() {
        assertThat(compile(seeded()).evaluate(List.of()).sufficientData()).isFalse();
        assertThat(compile(List.of(number("10"))).evaluate(List.of()).sufficientData()).isFalse();

        FormulaResult byZero = compile(List.of(number("1"), operator("/"), sum(variable("avg"))))
                .evaluate(List.of(term("RA", "10", "0")));
        assertThat(byZero.score()).isNull();
        assertThat(byZero.raw()).isNull();
    }

    @Test
    void anyScaleIsAllowedButAValueBeyondAWholeNumberIsNot() {
        SkillFormula wide = compile(List.of(number("200"), operator("*"), ratio()));
        SkillFormula negative = compile(List.of(number("0"), operator("-"), number("500")));
        SkillFormula huge = compile(List.of(number("999999999999"), operator("*"), number("999999999999")));
        List<FormulaTerm> perfect = List.of(term("RA", "100", "100"));

        assertThat(wide.evaluate(perfect).score()).isEqualTo(200);
        assertThat(negative.evaluate(perfect).score()).isEqualTo(-500);
        assertThat(huge.evaluate(perfect).sufficientData()).isFalse();
    }

    @Test
    void overallIsTheMeanBeforeRoundingOfTheSkillScores() {
        // 10 + 80 * r * r is not linear: the mean of the skills differs from the formula over mixed weights
        SkillFormula squared = compile(List.of(number("10"), operator("+"), number("80"), operator("*"), ratio(),
                operator("*"), ratio()));
        FormulaResult high = squared.evaluate(List.of(term("RA", "100", "100")));
        FormulaResult low = squared.evaluate(List.of(term("MC", "100", "0")));

        assertThat(squared.overall(List.of(high, high, low, low)).score()).isEqualTo(50);
        assertThat(squared.overall(List.of(high, squared.evaluate(List.of()))).sufficientData()).isFalse();
        assertThat(squared.overall(List.of()).sufficientData()).isFalse();
    }

    @Test
    void overallRoundsOnlyOnce() {
        SkillFormula seeded = compile(seeded());
        // raw 54.4 and 54.6 average to exactly 54.5, although both round to other whole numbers
        FormulaResult first = seeded.evaluate(List.of(term("RA", "100", "55.5")));
        FormulaResult second = seeded.evaluate(List.of(term("RA", "100", "55.75")));

        assertThat(seeded.overall(List.of(first, second)).score()).isEqualTo(55);
    }

    @Test
    void theDisplayRangeFollowsTheFormulaWhateverItsShape() {
        assertThat(compile(seeded()).displayRange(ONE_SKILL)).contains(new ScoreRange(10, 90));
        assertThat(compile(List.of(number("200"), operator("*"), ratio())).displayRange(ONE_SKILL))
                .contains(new ScoreRange(0, 200));
        assertThat(compile(List.of(number("90"), operator("-"), number("80"), operator("*"), ratio()))
                .displayRange(ONE_SKILL)).contains(new ScoreRange(10, 90));
        // 10 + 320 * r * (1 - r): both ends give 10, the peak of 90 is in the middle
        assertThat(compile(List.of(number("10"), operator("+"), number("320"), operator("*"), ratio(),
                operator("*"), group(number("1"), operator("-"), ratio()))).displayRange(ONE_SKILL))
                .contains(new ScoreRange(10, 90));
    }

    @Test
    void theDisplayRangeSkipsStepsWithNoScoreAndIsEmptyWhenNoneHasOne() {
        SkillFormula inverse = compile(List.of(number("100"), operator("/"),
                group(sum(variable("avg")), operator("/"), sum(number("1")))));
        SkillFormula never = compile(List.of(number("1"), operator("/"), number("0")));

        assertThat(inverse.displayRange(ONE_SKILL)).contains(new ScoreRange(1, 100));
        assertThat(never.displayRange(ONE_SKILL)).isEmpty();
        assertThat(compile(seeded()).displayRange(List.of(List.of()))).isEmpty();
    }

    /** The calculation {@code AggregationCore} had before the formula became data. */
    private static BigDecimal legacyScaled(List<FormulaTerm> terms) {
        BigDecimal weightedSum = BigDecimal.ZERO;
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (FormulaTerm term : terms) {
            weightedSum = weightedSum.add(term.weight().multiply(term.average(), MathContext.DECIMAL64)
                    .divide(BigDecimal.valueOf(100), MathContext.DECIMAL64));
            totalWeight = totalWeight.add(term.weight());
        }
        BigDecimal ratio = weightedSum.divide(totalWeight, MathContext.DECIMAL64);
        return BigDecimal.valueOf(10).add(BigDecimal.valueOf(80).multiply(ratio, MathContext.DECIMAL64));
    }
}
