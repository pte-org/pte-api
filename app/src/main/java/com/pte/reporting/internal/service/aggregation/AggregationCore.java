package com.pte.reporting.internal.service.aggregation;

import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.attempt.dto.response.AttemptScoreContextView;
import com.pte.itembank.TaskTypeCodeCompatibility;
import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.reporting.internal.formula.version.AppliedFormula;
import com.pte.scoring.dto.response.ReportScoringAnswerView;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The single computation behind every skill and Overall score (FR-18/19/20) and its explanation (FR-07): every
 * aggregate method and the explanation read the numbers from the trace this core builds, so the explanation can never
 * drift from the published figures. The arithmetic is the ACTIVE {@link SkillFormula}; this class chooses what it
 * runs over: per skill, the template's task types that carry a positive weight for that skill and have an average. A
 * weighted task type with nothing scored yet is left out (never counted as 0), while an item left blank counts as 0 in
 * its task type's average. No task type left is insufficient data. Only tested skills are traced; Overall is the mean
 * of the four skills before rounding, so it needs all four tested and scored.
 */
public final class AggregationCore {

    private static final MathContext MATH_CONTEXT = MathContext.DECIMAL64;

    private static final Map<Skill, Function<ExamDefinitionItemResponse, BigDecimal>> SKILL_WEIGHTS =
            new EnumMap<>(Skill.class);

    static {
        SKILL_WEIGHTS.put(Skill.SPEAKING, ExamDefinitionItemResponse::speakingWeight);
        SKILL_WEIGHTS.put(Skill.WRITING, ExamDefinitionItemResponse::writingWeight);
        SKILL_WEIGHTS.put(Skill.READING, ExamDefinitionItemResponse::readingWeight);
        SKILL_WEIGHTS.put(Skill.LISTENING, ExamDefinitionItemResponse::listeningWeight);
    }

    private AggregationCore() {
    }

    /** The formula and the scales it gives with these template weights. */
    public static ScoringBasis basis(List<ExamDefinitionItemResponse> items, AppliedFormula applied) {
        SkillFormula formula = applied.formula();
        Map<Skill, ScoreRange> scales = new EnumMap<>(Skill.class);
        List<List<BigDecimal>> allWeights = new ArrayList<>();
        for (Skill skill : Skill.values()) {
            List<BigDecimal> weights = items.stream().map(SKILL_WEIGHTS.get(skill))
                    .filter(weight -> weight != null && weight.signum() > 0).toList();
            if (!weights.isEmpty()) {
                allWeights.add(weights);
                formula.displayRange(List.of(weights)).ifPresent(range -> scales.put(skill, range));
            }
        }
        ScoreRange overall = allWeights.size() == Skill.values().length
                ? formula.displayRange(allWeights).orElse(null)
                : null;
        FormulaUsed used = new FormulaUsed(applied.versionNo(), formula.expression(), formula.rounding(),
                applied.blocks());
        return new ScoringBasis(formula, used, scales, overall);
    }

    /** {@code scoreOf} picks the selected score (reports) or the provisional one (the Host's live view). */
    public static AggregationTrace trace(List<ReportScoringAnswerView> answers,
            Function<ReportScoringAnswerView, Integer> scoreOf, AttemptScoreContextView context,
            ExamDefinitionResponse template, ScoringBasis basis) {
        List<TaskTypeAverageStep> averages = averages(answers, scoreOf, context.expectedItemsByTaskType());
        Map<String, BigDecimal> averageByTaskType = averages.stream()
                .collect(Collectors.toMap(TaskTypeAverageStep::taskType, TaskTypeAverageStep::average));
        List<ExamDefinitionItemResponse> items = template.items();
        Set<String> tested = ReportingConstants.TEMPLATE_POLICY_CUSTOM.equalsIgnoreCase(template.templatePolicy())
                ? testedSkills(context.testedSections(), items)
                : context.testedSections();
        List<Skill> scored = Arrays.stream(Skill.values()).filter(skill -> tested.contains(skill.name())).toList();
        return traced(averages, items, averageByTaskType, scored, basis);
    }

    /**
     * The same skill and Overall chains for task-type averages typed in by a platform user (the vendor simulator):
     * a skill is traced when the template weights any task type for it, Overall when it weights all four. A task type
     * left without an average is excluded exactly as in a real attempt. No answer or attempt is read.
     */
    public static AggregationTrace simulate(List<ExamDefinitionItemResponse> items, Map<String, BigDecimal> averages,
            ScoringBasis basis) {
        Map<String, BigDecimal> averageByTaskType = new HashMap<>();
        averages.forEach((taskType, average) -> averageByTaskType.put(key(taskType), average));
        List<Skill> weighted = Arrays.stream(Skill.values())
                .filter(skill -> weighs(items, SKILL_WEIGHTS.get(skill))).toList();
        return traced(List.of(), items, averageByTaskType, weighted, basis);
    }

    private static AggregationTrace traced(List<TaskTypeAverageStep> averageSteps,
            List<ExamDefinitionItemResponse> items, Map<String, BigDecimal> averages, List<Skill> traced,
            ScoringBasis basis) {
        Map<Skill, SkillTrace> skills = new EnumMap<>(Skill.class);
        Map<Skill, FormulaResult> results = new EnumMap<>(Skill.class);
        for (Skill skill : traced) {
            skills.put(skill, skill(items, averages, skill, basis, results));
        }
        SkillTrace overall = results.size() == Skill.values().length ? overall(results, basis) : null;
        return new AggregationTrace(averageSteps, skills, overall, basis.used());
    }

    private static boolean weighs(List<ExamDefinitionItemResponse> items,
            Function<ExamDefinitionItemResponse, BigDecimal> weightOf) {
        return items.stream().map(weightOf).anyMatch(weight -> weight != null && weight.signum() > 0);
    }

    /**
     * Custom templates only: a skill is tested when the exam has a section of that name, or when a task in a tested
     * section carries weight for it — a host may drop every Reading task yet keep Reading weight on Writing tasks.
     */
    private static Set<String> testedSkills(Set<String> testedSections, List<ExamDefinitionItemResponse> items) {
        Set<String> tested = new HashSet<>(testedSections);
        for (Skill skill : Skill.values()) {
            Function<ExamDefinitionItemResponse, BigDecimal> weightOf = SKILL_WEIGHTS.get(skill);
            boolean weighted = items.stream()
                    .filter(item -> testedSections.contains(item.section()))
                    .map(weightOf)
                    .anyMatch(weight -> weight != null && weight.signum() > 0);
            if (weighted) {
                tested.add(skill.name());
            }
        }
        return tested;
    }

    private static List<TaskTypeAverageStep> averages(List<ReportScoringAnswerView> answers,
            Function<ReportScoringAnswerView, Integer> scoreOf, Map<String, Integer> expectedItemsByTaskType) {
        Map<String, Integer> expected = new HashMap<>();
        expectedItemsByTaskType.forEach((taskType, count) -> expected.merge(key(taskType), count, Integer::sum));
        Map<String, Long> rowsByTaskType = answers.stream()
                .collect(Collectors.groupingBy(answer -> key(answer.taskType()), Collectors.counting()));
        Map<String, List<ReportScoringAnswerView>> scoredByTaskType = answers.stream()
                .filter(answer -> scoreOf.apply(answer) != null)
                .collect(Collectors.groupingBy(answer -> key(answer.taskType())));
        Set<String> taskTypes = new HashSet<>(scoredByTaskType.keySet());
        taskTypes.addAll(expected.keySet());
        List<TaskTypeAverageStep> result = new ArrayList<>();
        for (String taskType : taskTypes) {
            List<ReportScoringAnswerView> scored = scoredByTaskType.getOrDefault(taskType, List.of());
            // An item with no answer row at all was left blank: it counts as 0. A row that exists but has no score
            // (unscored task, AI still running) is not a blank and stays out of the average.
            long blanks = Math.max(0, expected.getOrDefault(taskType, 0) - rowsByTaskType.getOrDefault(taskType, 0L));
            long divisor = scored.size() + blanks;
            if (divisor == 0) {
                continue;
            }
            BigDecimal sum = scored.stream().map(answer -> BigDecimal.valueOf(scoreOf.apply(answer)))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            result.add(new TaskTypeAverageStep(taskType, scored.size(), (int) blanks, sum,
                    sum.divide(BigDecimal.valueOf(divisor), MATH_CONTEXT)));
        }
        result.sort(Comparator.comparing(TaskTypeAverageStep::taskType));
        return result;
    }

    private static SkillTrace skill(List<ExamDefinitionItemResponse> items, Map<String, BigDecimal> averages,
            Skill skill, ScoringBasis basis, Map<Skill, FormulaResult> results) {
        List<SkillTermStep> steps = new ArrayList<>();
        List<FormulaTerm> terms = new ArrayList<>();
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (ExamDefinitionItemResponse item : items) {
            BigDecimal weight = SKILL_WEIGHTS.get(skill).apply(item);
            if (weight == null || weight.signum() <= 0) {
                continue;
            }
            BigDecimal average = averages.get(key(item.taskType()));
            steps.add(new SkillTermStep(item.taskType(), weight, average, null, average == null));
            if (average != null) {
                terms.add(new FormulaTerm(item.taskType(), weight, average));
                totalWeight = totalWeight.add(weight);
            }
        }
        FormulaResult result = basis.formula().evaluate(terms);
        results.put(skill, result);
        ScoreRange scale = basis.skillScales().get(skill);
        return new SkillTrace(steps, null, totalWeight, null, result.raw(), result.score(), result.sufficientData(),
                result.sums(), Map.of(), scale == null ? null : scale.min(), scale == null ? null : scale.max());
    }

    private static SkillTrace overall(Map<Skill, FormulaResult> results, ScoringBasis basis) {
        FormulaResult result = basis.formula().overall(List.copyOf(results.values()));
        Map<Skill, BigDecimal> inputs = new EnumMap<>(Skill.class);
        results.forEach((skill, skillResult) -> inputs.put(skill, skillResult.raw()));
        ScoreRange scale = basis.overallScale();
        return new SkillTrace(List.of(), null, null, null, result.raw(), result.score(), result.sufficientData(),
                List.of(), inputs, scale == null ? null : scale.min(), scale == null ? null : scale.max());
    }

    private static String key(String taskType) {
        return TaskTypeCodeCompatibility.normalizeTaskTypeKey(taskType);
    }
}
