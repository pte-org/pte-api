package com.pte.scoring.rubric;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.pte.scoring.rubric.RubricTestSupport.CATALOG;
import static com.pte.scoring.rubric.RubricTestSupport.effective;
import static com.pte.scoring.rubric.RubricTestSupport.scores;
import static com.pte.scoring.rubric.RubricTestSupport.set;
import static com.pte.shared.formula.FormulaBlock.group;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;

/** A task type's own formula and rounding, and what scoring does when a formula cannot be used. */
class RubricScorerFormulaTest {

    private static final int PASSAGE = 10;

    private static EffectiveRubric with(String taskType, ScoreRounding rounding, FormulaBlock... blocks) {
        List<FormulaBlock> formula = blocks.length == 0 ? null : List.of(blocks);
        return new EffectiveRubric(RubricTestSupport.task(taskType),
                CATALOG.defaultParameters(taskType).withItemFormula(formula, rounding));
    }

    private static ScoreTrace readAloud(EffectiveRubric rubric, int content, int pronunciation, int fluency) {
        return RubricScorer.score(rubric, new TraitScoreSet(
                scores("CONTENT", content, "PRONUNCIATION", pronunciation, "ORAL_FLUENCY", fluency), PASSAGE));
    }

    /** Every combination of every trait-scored task: the same score as summing points over maxima, half-up. */
    @Test
    void theDefaultFormulaGivesTheScoreItAlwaysDid() {
        for (TaskRubric task : CATALOG.all()) {
            if (task.isObjective()) {
                continue;
            }
            EffectiveRubric rubric = effective(task.taskType());
            forEveryCombination(rubric, new LinkedHashMap<>(), 0, points -> {
                ScoreTrace trace = RubricScorer.score(rubric, new TraitScoreSet(points, PASSAGE));
                if (trace.gateTriggeredBy() == null) {
                    long achieved = points.values().stream().mapToLong(Integer::longValue).sum();
                    long maximum = trace.contributions().stream().mapToLong(TraitContribution::max).sum();
                    int expected = BigDecimal.valueOf(achieved * 100)
                            .divide(BigDecimal.valueOf(maximum), 0, RoundingMode.HALF_UP).intValueExact();
                    assertThat(trace.itemScore()).as(task.taskType() + " " + points).isEqualTo(expected);
                }
            });
        }
    }

    private static void forEveryCombination(EffectiveRubric rubric, Map<String, Integer> points, int index,
                                            java.util.function.Consumer<Map<String, Integer>> check) {
        if (index == rubric.task().traits().size()) {
            check.accept(points);
            return;
        }
        TraitDefinition trait = rubric.task().traits().get(index);
        for (int value = 0; value <= rubric.maxOf(trait, PASSAGE); value++) {
            points.put(trait.key(), value);
            forEveryCombination(rubric, points, index + 1, check);
        }
        points.remove(trait.key());
    }

    /** Pronunciation counted twice: (10 + 2 × 3 + 5) ÷ (10 + 2 × 5 + 5) × 100 = 84. */
    @Test
    void theTaskTypesOwnFormulaDecidesTheScore() {
        EffectiveRubric rubric = with("READ_ALOUD", null, group(variable("score:CONTENT"), operator("+"),
                        number("2"), operator("*"), variable("score:PRONUNCIATION"), operator("+"),
                        variable("score:ORAL_FLUENCY")), operator("/"),
                group(variable("max:CONTENT"), operator("+"), number("2"), operator("*"),
                        variable("max:PRONUNCIATION"), operator("+"), variable("max:ORAL_FLUENCY")),
                operator("*"), number("100"));

        ScoreTrace trace = readAloud(rubric, 10, 3, 5);

        assertThat(trace.itemScore()).isEqualTo(84);
        assertThat(trace.formula()).isEqualTo(rubric.parameters().itemFormula());
        assertThat(trace.rounding()).isEqualTo(ScoreRounding.HALF_UP);
    }

    @Test
    void aGateStillZeroesTheItemWhateverTheFormulaSays() {
        ScoreTrace trace = readAloud(effective("READ_ALOUD"), 0, 5, 5);
        assertThat(trace.gateTriggeredBy()).isNull();

        EffectiveRubric gated = with("DESCRIBE_IMAGE", null, number("50"));
        ScoreTrace zeroed = RubricScorer.score(gated,
                set(scores("CONTENT", 0, "PRONUNCIATION", 5, "ORAL_FLUENCY", 5)));
        assertThat(zeroed.itemScore()).isZero();
        assertThat(zeroed.gateTriggeredBy()).isEqualTo("CONTENT");
        assertThat(zeroed.formula()).isNull();
    }

    /** Pronunciation 3 of 5 and fluency 2 of 5 with Content 2.5 of the passage: exactly 62.5. */
    @ParameterizedTest
    @CsvSource({"HALF_UP, 63", "HALF_EVEN, 62", "FLOOR, 62", "CEILING, 63"})
    void theChosenRoundingAppliesToTheDefaultFormulaToo(ScoreRounding rounding, int expected) {
        ScoreTrace trace = RubricScorer.score(with("DESCRIBE_IMAGE", rounding),
                set(scores("CONTENT", 4, "PRONUNCIATION", 3, "ORAL_FLUENCY", 3)));

        assertThat(trace.rawPercent()).isEqualByComparingTo("62.5");
        assertThat(trace.itemScore()).isEqualTo(expected);
        assertThat(trace.formula()).isNull();
        assertThat(trace.rounding()).isEqualTo(rounding);
    }

    @Test
    void aResultOutsideTheRangeIsHeldAtTheEndItPassed() {
        ScoreTrace high = RubricScorer.score(
                with("READ_ALOUD", null, variable("score:CONTENT"), operator("/"), number("1.6")),
                new TraitScoreSet(scores("CONTENT", 180, "PRONUNCIATION", 1, "ORAL_FLUENCY", 1), 180));
        assertThat(high.rawPercent()).isEqualByComparingTo("112.5");
        assertThat(high.itemScore()).isEqualTo(100);

        ScoreTrace low = readAloud(with("READ_ALOUD", null, number("0"), operator("-"),
                variable("score:CONTENT")), 8, 1, 1);
        assertThat(low.rawPercent()).isEqualByComparingTo("-8");
        assertThat(low.itemScore()).isZero();
    }

    @Test
    void aFormulaThatGivesNoValueFallsBackToTheDefaultOne() {
        EffectiveRubric dividing = with("READ_ALOUD", null, variable("max:CONTENT"), operator("/"),
                group(variable("max:PRONUNCIATION"), operator("-"), variable("score:PRONUNCIATION")));
        EffectiveRubric unreadable = with("READ_ALOUD", null, variable("score:GRAMMAR"));
        ScoreTrace expected = readAloud(effective("READ_ALOUD"), 8, 5, 4);

        for (EffectiveRubric rubric : new ArrayList<>(List.of(dividing, unreadable))) {
            assertThat(readAloud(rubric, 8, 5, 4)).isEqualTo(expected);
        }
        assertThat(expected.formula()).isNull();
    }
}
