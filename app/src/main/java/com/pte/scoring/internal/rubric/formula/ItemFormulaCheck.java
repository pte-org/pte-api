package com.pte.scoring.internal.rubric.formula;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckResponse;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckResponse.Violation;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.ItemFormula;
import com.pte.scoring.rubric.LevelRules;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.TaskRubric;
import com.pte.scoring.rubric.TraitContribution;
import com.pte.scoring.rubric.TraitDefinition;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.FormulaError;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.FormulaParser;
import com.pte.shared.formula.Fraction;
import com.pte.shared.formula.ScoreRounding;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Whether a task type's item formula may be stored: it parses, never divides by zero and stays within 0-100 for
 * every combination of trait points an answer can reach (those a gate zeroes are never worked out). Where there are
 * too many combinations only 0, 1, the middle and the maximum of each trait are tried.
 */
public final class ItemFormulaCheck {

    private static final List<Integer> SAMPLED_WORD_COUNTS = List.of(1, 2,
            RubricConstants.MAX_CHECKED_WORD_COUNT / 2, RubricConstants.MAX_CHECKED_WORD_COUNT);

    private final EffectiveRubric rubric;
    private final FormulaExpression formula;
    private final List<Violation> violations = new ArrayList<>();
    private Fraction lowest;
    private Fraction highest;
    private boolean reportedZeroDivisor;
    private boolean reportedOutOfRange;

    private ItemFormulaCheck(EffectiveRubric rubric, FormulaExpression formula) {
        this.rubric = rubric;
        this.formula = formula;
    }

    /** Refuses parameters whose formula or rounding may not be stored, naming a combination that fails. */
    public static void require(TaskRubric task, RubricParameters parameters) {
        if (task.isObjective()) {
            if (parameters.itemFormula() != null || parameters.itemRounding() != ScoreRounding.HALF_UP) {
                throw refused(RubricConstants.ITEM_FORMULA_NOT_ALLOWED, task, List.of(), List.of());
            }
            return;
        }
        if (parameters.itemFormula() == null) {
            return;
        }
        ItemFormulaCheckResponse result = check(task, parameters, parameters.itemFormula());
        if (result.valid()) {
            return;
        }
        String code = result.errors().isEmpty() ? result.violations().get(0).code()
                : RubricConstants.ITEM_FORMULA_INVALID;
        throw refused(code, task, result.errors(), result.violations());
    }

    /** {@code blocks} null means the default formula. The task type must be scored by traits. */
    static ItemFormulaCheckResponse check(TaskRubric task, RubricParameters parameters, List<FormulaBlock> blocks) {
        FormulaExpression expression = null;
        if (blocks != null) {
            FormulaParser parser = new FormulaParser(ItemFormula.vocabulary(task));
            expression = parser.parse(blocks);
            if (expression == null) {
                return new ItemFormulaCheckResponse(false, parser.errors(), List.of(), null, null, null);
            }
        }
        ItemFormulaCheck check = new ItemFormulaCheck(new EffectiveRubric(task, parameters), expression);
        check.tryCombinations();
        return new ItemFormulaCheckResponse(check.violations.isEmpty(), List.of(), check.violations,
                decimal(check.lowest), decimal(check.highest), expression == null ? null : expression.text());
    }

    private void tryCombinations() {
        boolean perWord = rubric.task().traits().stream()
                .anyMatch(trait -> LevelRules.scaleOf(rubric.task(), rubric.parameters(), trait).isPerWord());
        List<Integer> wordCounts = perWord
                ? IntStream.rangeClosed(1, RubricConstants.MAX_CHECKED_WORD_COUNT).boxed().toList()
                : Collections.singletonList(null);
        boolean sampled = combinations(wordCounts) > RubricConstants.MAX_FORMULA_CHECK_COMBINATIONS;
        if (sampled && perWord) {
            wordCounts = SAMPLED_WORD_COUNTS;
        }
        for (Integer wordCount : wordCounts) {
            fill(new TraitContribution[rubric.task().traits().size()], 0, wordCount, sampled);
        }
    }

    /** How many sets of points every combination would be, counted no further than the limit needs. */
    private long combinations(List<Integer> wordCounts) {
        long limit = RubricConstants.MAX_FORMULA_CHECK_COMBINATIONS;
        long total = 0;
        for (Integer wordCount : wordCounts) {
            long product = 1;
            for (TraitDefinition trait : rubric.task().traits()) {
                long choices = rubric.maxOf(trait, wordCount) - lowestPoints(trait) + 1L;
                product = Math.min(product * choices, limit + 1);
            }
            total = Math.min(total + product, limit + 1);
        }
        return total;
    }

    private void fill(TraitContribution[] points, int index, Integer wordCount, boolean sampled) {
        if (index == points.length) {
            evaluate(List.of(points), wordCount);
            return;
        }
        TraitDefinition trait = rubric.task().traits().get(index);
        int max = rubric.maxOf(trait, wordCount);
        int from = lowestPoints(trait);
        IntStream choices = sampled
                ? IntStream.of(0, 1, max / 2, max).filter(value -> value >= from && value <= max).distinct()
                : IntStream.rangeClosed(from, max);
        choices.forEach(value -> {
            points[index] = new TraitContribution(trait.key(), value, max);
            fill(points, index + 1, wordCount, sampled);
        });
    }

    /** A gate trait that scores 0 zeroes the item before the formula is reached. */
    private int lowestPoints(TraitDefinition trait) {
        return rubric.isGateEnabled(trait.key()) ? 1 : 0;
    }

    private void evaluate(List<TraitContribution> points, Integer wordCount) {
        Fraction value = formula == null ? ItemFormula.defaultValue(points)
                : ItemFormula.value(formula, points).orElse(null);
        if (value == null) {
            if (!reportedZeroDivisor) {
                violations.add(violation(RubricConstants.ITEM_FORMULA_DIVIDE_BY_ZERO, points, wordCount));
                reportedZeroDivisor = true;
            }
            return;
        }
        lowest = lowest == null || value.compareTo(lowest) < 0 ? value : lowest;
        highest = highest == null || value.compareTo(highest) > 0 ? value : highest;
        boolean outOfRange = value.compareTo(Fraction.of(0)) < 0
                || value.compareTo(Fraction.of(RubricConstants.MAX_ITEM_SCORE)) > 0;
        if (outOfRange && !reportedOutOfRange) {
            violations.add(violation(RubricConstants.ITEM_FORMULA_OUT_OF_RANGE, points, wordCount));
            reportedOutOfRange = true;
        }
    }

    private static Violation violation(String code, List<TraitContribution> points, Integer wordCount) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        points.forEach(point -> scores.put(point.key(), point.achieved()));
        return new Violation(code, scores, wordCount);
    }

    private static BigDecimal decimal(Fraction value) {
        return value == null ? null : value.toDecimal(MathContext.DECIMAL64);
    }

    private static RubricVersionException refused(String code, TaskRubric task, List<FormulaError> errors,
                                                  List<Violation> violations) {
        return new RubricVersionException(HttpStatus.BAD_REQUEST, code,
                new Refusal(task.taskType(), errors, violations));
    }

    /** What the error response carries besides the code: which task type, and what is wrong with its formula. */
    public record Refusal(String taskType, List<FormulaError> errors, List<Violation> violations) {
    }
}
