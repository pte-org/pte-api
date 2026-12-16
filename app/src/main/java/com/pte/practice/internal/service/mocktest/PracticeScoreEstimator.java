package com.pte.practice.internal.service.mocktest;

import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.itembank.TaskTypeCodeCompatibility;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeScoringStatus;
import com.pte.practice.internal.dto.response.mocktest.PracticeEstimatedScoresResponse;
import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.SkillFormulaProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Estimates the skill and overall scores of a mock test from its item scores, with the same ACTIVE formula as the
 * exam. Per skill, the formula runs over the task types the template weights for it that have a score; Overall is the
 * mean of the four skills before rounding, so it needs all four.
 *
 * <p>Differences from the exam, on purpose: a skipped or never-answered item counts as 0 (otherwise skipping most of
 * the test would still give a high score), and an item that failed to score is excluded and counted.
 */
@Component
public class PracticeScoreEstimator {

    private static final MathContext MATH = MathContext.DECIMAL64;
    private static final String OVERALL = "overall";

    private static final Map<String, Function<ExamDefinitionItemResponse, BigDecimal>> SKILL_WEIGHTS =
            new LinkedHashMap<>();

    static {
        SKILL_WEIGHTS.put("speaking", ExamDefinitionItemResponse::speakingWeight);
        SKILL_WEIGHTS.put("writing", ExamDefinitionItemResponse::writingWeight);
        SKILL_WEIGHTS.put("reading", ExamDefinitionItemResponse::readingWeight);
        SKILL_WEIGHTS.put("listening", ExamDefinitionItemResponse::listeningWeight);
    }

    public enum ItemOutcome { SCORED, SCORING, FAILED, MISSING }

    /** One item of the test; {@code rawScore} (0-100) is read only for SCORED. */
    public record ScoredItem(String taskCode, ItemOutcome outcome, int rawScore) {
        public static ScoredItem scored(String taskCode, int rawScore) {
            return new ScoredItem(taskCode, ItemOutcome.SCORED, rawScore);
        }

        public static ScoredItem of(String taskCode, ItemOutcome outcome) {
            return new ScoredItem(taskCode, outcome, 0);
        }
    }

    /** The item scores of a mock test so far, and what was left out of them. */
    private record Averages(Map<String, BigDecimal> byType, int skipped, int excluded, boolean pending) {
    }

    private final SkillFormulaProvider formulas;

    public PracticeScoreEstimator(SkillFormulaProvider formulas) {
        this.formulas = formulas;
    }

    /** For a list of tests: read once, then pass to {@link #overall}. */
    public SkillFormula currentFormula() {
        return formulas.active();
    }

    /**
     * The formula a session is estimated with: the version pinned when it completed, else (a session completed before
     * the pin existed, or a pin that cannot be read) the ACTIVE one.
     */
    public SkillFormula formulaFor(UUID pinnedVersionPublicId) {
        if (pinnedVersionPublicId != null) {
            try {
                return formulas.version(pinnedVersionPublicId);
            } catch (RuntimeException ex) {
                // fall through to the active formula
            }
        }
        return formulas.active();
    }

    public PracticeEstimatedScoresResponse estimate(List<ScoredItem> items,
            List<ExamDefinitionItemResponse> templateItems) {
        return estimate(formulas.active(), items, templateItems);
    }

    public PracticeEstimatedScoresResponse estimate(SkillFormula formula, List<ScoredItem> items,
            List<ExamDefinitionItemResponse> templateItems) {
        Averages averages = averages(items);
        Map<String, FormulaResult> results = skillResults(formula, averages, templateItems);
        Map<String, ScoreRange> scales = scales(formula, templateItems);
        return new PracticeEstimatedScoresResponse(
                formula.overall(List.copyOf(results.values())).score(),
                results.get("speaking").score(), results.get("writing").score(),
                results.get("reading").score(), results.get("listening").score(),
                averages.skipped(), averages.excluded(), averages.pending(), scales);
    }

    /** The overall estimate alone, without the work of the scales. */
    public Integer overall(SkillFormula formula, List<ScoredItem> items,
            List<ExamDefinitionItemResponse> templateItems) {
        Map<String, FormulaResult> results = skillResults(formula, averages(items), templateItems);
        return formula.overall(List.copyOf(results.values())).score();
    }

    /** The range of that overall estimate with the template's weights; null when the template cannot give one. */
    public ScoreRange overallScale(SkillFormula formula, List<ExamDefinitionItemResponse> templateItems) {
        return scales(formula, templateItems).get(OVERALL);
    }

    static ScoredItem toScoredItem(PracticeResponse item) {
        if (item.getStatus() != PracticeResponseStatus.ANSWERED) {
            return ScoredItem.of(item.getTaskCode(), ItemOutcome.MISSING);
        }
        Integer score = item.getAiScore() != null ? item.getAiScore() : item.getObjectiveScore();
        if (score != null) {
            return ScoredItem.scored(item.getTaskCode(), score);
        }
        boolean failed = item.getScoringStatus() == PracticeScoringStatus.FAILED;
        return ScoredItem.of(item.getTaskCode(), failed ? ItemOutcome.FAILED : ItemOutcome.SCORING);
    }

    private static Averages averages(List<ScoredItem> items) {
        Map<String, BigDecimal> sumByType = new HashMap<>();
        Map<String, Integer> countByType = new HashMap<>();
        int skipped = 0;
        int excluded = 0;
        boolean pending = false;
        for (ScoredItem item : items) {
            String type = TaskTypeCodeCompatibility.normalizeTaskTypeKey(item.taskCode());
            switch (item.outcome()) {
                case SCORED -> add(sumByType, countByType, type, item.rawScore());
                case MISSING -> {
                    skipped++;
                    add(sumByType, countByType, type, 0);
                }
                case SCORING -> pending = true;
                case FAILED -> excluded++;
            }
        }
        Map<String, BigDecimal> byType = new HashMap<>();
        sumByType.forEach((type, sum) -> byType.put(type,
                sum.divide(BigDecimal.valueOf(countByType.get(type)), MATH)));
        return new Averages(byType, skipped, excluded, pending);
    }

    private static void add(Map<String, BigDecimal> sums, Map<String, Integer> counts, String type, int raw) {
        sums.merge(type, BigDecimal.valueOf(raw), BigDecimal::add);
        counts.merge(type, 1, Integer::sum);
    }

    private static Map<String, FormulaResult> skillResults(SkillFormula formula, Averages averages,
            List<ExamDefinitionItemResponse> templateItems) {
        Map<String, FormulaResult> results = new LinkedHashMap<>();
        SKILL_WEIGHTS.forEach((skill, weightOf) -> results.put(skill,
                formula.evaluate(terms(templateItems, averages.byType(), weightOf))));
        return results;
    }

    private static List<FormulaTerm> terms(List<ExamDefinitionItemResponse> templateItems,
            Map<String, BigDecimal> avgByType, Function<ExamDefinitionItemResponse, BigDecimal> weightOf) {
        List<FormulaTerm> terms = new ArrayList<>();
        for (ExamDefinitionItemResponse item : templateItems) {
            BigDecimal weight = weightOf.apply(item);
            if (weight == null || weight.signum() <= 0) {
                continue;
            }
            String type = TaskTypeCodeCompatibility.normalizeTaskTypeKey(
                    item.taskTypeKey() == null ? item.taskType() : item.taskTypeKey());
            BigDecimal average = avgByType.get(type);
            if (average != null) {
                terms.add(new FormulaTerm(type, weight, average));
            }
        }
        return terms;
    }

    /** Each score's range with the template's weights; a score the template cannot give has none. */
    private static Map<String, ScoreRange> scales(SkillFormula formula,
            List<ExamDefinitionItemResponse> templateItems) {
        Map<String, ScoreRange> scales = new LinkedHashMap<>();
        List<List<BigDecimal>> allWeights = new ArrayList<>();
        SKILL_WEIGHTS.forEach((skill, weightOf) -> {
            List<BigDecimal> weights = templateItems.stream().map(weightOf)
                    .filter(weight -> weight != null && weight.signum() > 0).toList();
            if (!weights.isEmpty()) {
                allWeights.add(weights);
                formula.displayRange(List.of(weights)).ifPresent(range -> scales.put(skill, range));
            }
        });
        if (allWeights.size() == SKILL_WEIGHTS.size()) {
            formula.displayRange(allWeights).ifPresent(range -> scales.put(OVERALL, range));
        }
        return scales;
    }
}
