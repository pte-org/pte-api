package com.pte.reporting.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptScoreContextView;
import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.formula.TestFormulas;
import com.pte.reporting.internal.formula.version.ActiveSkillFormulaProvider;
import com.pte.reporting.internal.formula.version.AppliedFormula;
import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.scoring.ScoringService;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Rewritten for spec FR-18/19/20 (plans/score-template-exam-generation,
 * Plan A / Phase 5) — replaces the old "every answer contributes equal
 * weight, task→skill via a hardcoded config file" model entirely. Weights
 * and which task types belong to a template come from a mocked {@code
 * ScoreTemplateService.getByPublicId} response; "tested skills" come from
 * a mocked {@code AttemptService.getScoreContext}.
 */
@ExtendWith(MockitoExtension.class)
class ScoreAggregationServiceTest {

    private static final UUID ATTEMPT_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID TEMPLATE_ID = UUID.randomUUID();

    @Mock
    private ScoringService scoringService;
    @Mock
    private AttemptService attemptService;
    @Mock
    private ExamDefinitionService examDefinitionService;
    @Mock
    private ActiveSkillFormulaProvider formulas;

    private ScoreAggregationService service;

    @BeforeEach
    void setUp() {
        lenient().when(formulas.applied()).thenReturn(TestFormulas.seeded());
        service = new ScoreAggregationService(scoringService, attemptService, examDefinitionService, formulas);
    }

    private void stubTestedSections(String... sections) {
        when(attemptService.getScoreContext(ATTEMPT_ID))
                .thenReturn(new AttemptScoreContextView(TEMPLATE_ID, Set.of(sections)));
    }

    private void stubTemplate(ExamDefinitionItemResponse... items) {
        when(examDefinitionService.getByPublicId(TEMPLATE_ID))
                .thenReturn(new ExamDefinitionResponse(TEMPLATE_ID, "APEUNI_V5", 1, "APEUni V5", "ACTIVE", List.of(items)));
    }

    private void stubAnswers(ReportScoringAnswerView... answers) {
        when(scoringService.getReportScoringInputsForAttempt(TENANT_ID, ATTEMPT_ID)).thenReturn(List.of(answers));
    }

    private ReportScoringAnswerView answer(String taskType, int aiScore, int examinerScore,
            String selectedSource, Integer selectedScore) {
        String method = selectedSource == null ? "OBJECTIVE" : "AI_TEXT";
        return new ReportScoringAnswerView(UUID.randomUUID(), ATTEMPT_ID, TEMPLATE_ID, taskType, "READING",
                method, aiScore, "REAL", "test-provider", "test-model", "v1", examinerScore,
                selectedSource, selectedScore, true, null, 0);
    }

    /** AI-scored, no source chosen yet: only its provisional score exists. */
    private ReportScoringAnswerView unselectedAiAnswer(String taskType, int aiScore) {
        return new ReportScoringAnswerView(UUID.randomUUID(), ATTEMPT_ID, TEMPLATE_ID, taskType, "SPEAKING",
                "AI_SPEECH", aiScore, "REAL", "test-provider", "test-model", "v1", null,
                null, null, false, "NO_SELECTED_SOURCE", 0, aiScore);
    }

    private ReportScoringAnswerView answer(String taskType, int selectedScore) {
        return answer(taskType, selectedScore, selectedScore, null, selectedScore);
    }

    /** One row, only the given skill's weight column set to a non-zero value; every other weight column is 0. */
    private ExamDefinitionItemResponse item(String taskType, BigDecimal overall, BigDecimal speaking,
                                            BigDecimal writing, BigDecimal reading, BigDecimal listening) {
        return new ExamDefinitionItemResponse(taskType, "SPEAKING", 0, 1, 1, 0, 0, "AI_SPEECH",
                overall, speaking, writing, reading, listening);
    }

    private static BigDecimal bd(double value) {
        return BigDecimal.valueOf(value);
    }

    @Test
    void aggregate_oneContributingTaskType_matchesFr18ByHand() {
        // weight=10, avgRaw=50 -> 10 + 80*(10*50/100)/10 = 10 + 80*0.5 = 50
        stubTestedSections("READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 50));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        SkillScore reading = summary.skillScores().get(Skill.READING);
        assertThat(reading.sufficientData()).isTrue();
        assertThat(reading.score()).isEqualTo(50);
        assertThat(reading.appliedWeight()).isEqualByComparingTo(bd(10));
    }

    @Test
    void aggregate_twoContributingTaskTypes_weightsAverageCorrectly() {
        // item A: weight=20, avgRaw=100 -> contributes 20
        // item B: weight=5,  avgRaw=0   -> contributes 0
        // Σw=25, Σ(w*avg/100)=20 -> ratio=0.8 -> 10+64=74
        stubTestedSections("READING");
        stubTemplate(
                item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(20), bd(0)),
                item("MC_READING_MULTIPLE", bd(0), bd(0), bd(0), bd(5), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 100), answer("MC_READING_MULTIPLE", 0));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(74);
    }

    @Test
    void aggregate_taskTypeInTemplateButZeroScoredAnswers_excludedFromNumeratorAndDenominator() {
        // MC_READING_MULTIPLE has weight 90 but NO scored answer yet — must be
        // dropped entirely, not treated as avgRaw=0 (which would drag the score down).
        stubTestedSections("READING");
        stubTemplate(
                item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)),
                item("MC_READING_MULTIPLE", bd(0), bd(0), bd(0), bd(90), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 50));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Same result as the single-item case above (50), NOT dragged toward 10.
        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(50);
    }

    private void stubExpectedItems(Map<String, Integer> expectedByTaskType, String... sections) {
        when(attemptService.getScoreContext(ATTEMPT_ID)).thenReturn(
                new AttemptScoreContextView(TEMPLATE_ID, 1, Set.of(sections), expectedByTaskType));
    }

    @Test
    void aggregate_blankItemsCountAsZeroInTheirTaskTypeAverage() {
        // 5 items expected, 2 answered with 80 and 60 -> (80+60+0+0+0)/5 = 28 -> 10 + 80*0.28 = 32
        stubExpectedItems(Map.of("MC_READING_SINGLE", 5), "READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 80), answer("MC_READING_SINGLE", 60));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(32);
    }

    @Test
    void aggregate_taskTypeLeftEntirelyBlankStaysInTheFormulaAtZero() {
        // A is fully answered (100), B (same weight) is entirely blank -> ratio 0.5 -> 50, not 90.
        stubExpectedItems(Map.of("MC_READING_SINGLE", 1, "MC_READING_MULTIPLE", 2), "READING");
        stubTemplate(
                item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)),
                item("MC_READING_MULTIPLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 100));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(50);
    }

    @Test
    void aggregate_skillLeftEntirelyBlankScoresTheScaleFloor() {
        stubExpectedItems(Map.of("MC_READING_SINGLE", 3), "READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers();

        SkillScore reading = service.aggregate(ATTEMPT_ID, TENANT_ID).skillScores().get(Skill.READING);

        assertThat(reading.sufficientData()).isTrue();
        assertThat(reading.score()).isEqualTo(10);
    }

    @Test
    void aggregate_unscoredAnswerRowIsNotABlank() {
        // The row exists (AI still running, no score): it is neither averaged in nor counted as a blank.
        stubExpectedItems(Map.of("MC_READING_SINGLE", 2), "READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 80),
                unselectedAiAnswer("MC_READING_SINGLE", 70));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Only the 80 is averaged: 10 + 80*0.8 = 74.
        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(74);
    }

    @Test
    void aggregate_skillTestedButNoContributingTaskTypeScoredYet_insufficientDataNoException() {
        // Simulates AI grading still in flight for every weighted task type of this skill.
        stubTestedSections("SPEAKING");
        stubTemplate(item("READ_ALOUD", bd(4), bd(9), bd(0), bd(0), bd(0)));
        stubAnswers(); // nothing scored yet

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        SkillScore speaking = summary.skillScores().get(Skill.SPEAKING);
        assertThat(speaking.sufficientData()).isFalse();
        assertThat(speaking.score()).isNull();
        assertThat(speaking.appliedWeight()).isZero();
    }

    @Test
    void aggregate_oneSkillWithoutData_overallIsInsufficient() {
        stubTestedSections("SPEAKING", "WRITING", "READING", "LISTENING");
        // Only Speaking has a weighted task type, so the other three skills have nothing to average.
        stubTemplate(item("READ_ALOUD", bd(0), bd(9), bd(0), bd(0), bd(0)));
        stubAnswers(answer("READ_ALOUD", 100));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.overall()).isNotNull();
        assertThat(summary.overall().sufficientData()).isFalse();
    }

    @Test
    void aggregate_roundingBoundary_halfUp() {
        // avg of 8 answers = 405/8 = 50.625 -> 10 + 0.8*50.625 = 50.5 exactly -> rounds to 51.
        stubTestedSections("READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(1), bd(0)));
        stubAnswers(
                answer("MC_READING_SINGLE", 50), answer("MC_READING_SINGLE", 50),
                answer("MC_READING_SINGLE", 50), answer("MC_READING_SINGLE", 50),
                answer("MC_READING_SINGLE", 50), answer("MC_READING_SINGLE", 50),
                answer("MC_READING_SINGLE", 50), answer("MC_READING_SINGLE", 55));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(51);
    }

    @Test
    void aggregate_partialSkillExam_resultOnlyContainsTestedSkills() {
        stubTestedSections("SPEAKING", "READING");
        stubTemplate(
                // REPEAT_SENTENCE also carries a LISTENING weight in the real V5 table —
                // LISTENING must NOT appear in the result even though this row has data for it.
                item("REPEAT_SENTENCE", bd(7), bd(16), bd(0), bd(0), bd(17)),
                item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(3), bd(0)));
        stubAnswers(answer("REPEAT_SENTENCE", 80), answer("MC_READING_SINGLE", 60));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores()).containsOnlyKeys(Skill.SPEAKING, Skill.READING);
    }

    @Test
    void aggregate_customTemplateKeepsSkillWeightedByTasksOfOtherSections() {
        // A host dropped every READING task, but the WRITING task still carries all of the Reading weight.
        stubTestedSections("SPEAKING", "WRITING", "LISTENING");
        when(examDefinitionService.getByPublicId(TEMPLATE_ID)).thenReturn(new ExamDefinitionResponse(TEMPLATE_ID,
                "HOST_X", 1, "Host", "ACTIVE", null, List.of(
                        sectionItem("READ_ALOUD", "SPEAKING", 10, 100, 0, 0, 0),
                        sectionItem("WRITE_ESSAY", "WRITING", 10, 0, 100, 100, 0),
                        sectionItem("SUMMARIZE_SPOKEN_TEXT", "LISTENING", 10, 0, 0, 0, 100)),
                "CUSTOM", UUID.randomUUID(), UUID.randomUUID()));
        stubAnswers(answer("WRITE_ESSAY", 60));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores()).containsKey(Skill.READING);
        assertThat(summary.skillScores().get(Skill.READING).sufficientData()).isTrue();
        assertThat(summary.overall()).isNotNull();
    }

    @Test
    void aggregate_standardTemplateDoesNotReportSkillWithoutItsSection() {
        stubTestedSections("SPEAKING", "WRITING", "LISTENING");
        when(examDefinitionService.getByPublicId(TEMPLATE_ID)).thenReturn(new ExamDefinitionResponse(TEMPLATE_ID,
                "APEUNI_V5", 1, "APEUni", "ACTIVE", null, List.of(
                        sectionItem("WRITE_ESSAY", "WRITING", 10, 0, 100, 100, 0)),
                "STANDARD_PTE", null, null));
        stubAnswers(answer("WRITE_ESSAY", 60));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores()).doesNotContainKey(Skill.READING);
        assertThat(summary.overall()).isNull();
    }

    private ExamDefinitionItemResponse sectionItem(String taskType, String section, int overall, int speaking,
            int writing, int reading, int listening) {
        return new ExamDefinitionItemResponse(taskType, section, 0, 1, 1, 0, 0, "AI_SPEECH",
                bd(overall), bd(speaking), bd(writing), bd(reading), bd(listening));
    }

    @Test
    void aggregate_allFourSkillsTested_overallIsTheMeanOfTheSkillsAndIgnoresTheOverallWeight() {
        stubTestedSections("SPEAKING", "WRITING", "READING", "LISTENING");
        stubTemplate(
                item("READ_ALOUD", bd(97), bd(9), bd(0), bd(0), bd(0)),
                item("WRITE_ESSAY", bd(1), bd(0), bd(5), bd(0), bd(0)),
                item("MC_READING_SINGLE", bd(1), bd(0), bd(0), bd(5), bd(0)),
                item("SUMMARIZE_SPOKEN_TEXT", bd(1), bd(0), bd(0), bd(0), bd(5)));
        stubAnswers(answer("READ_ALOUD", 100), answer("WRITE_ESSAY", 75), answer("MC_READING_SINGLE", 50),
                answer("SUMMARIZE_SPOKEN_TEXT", 25));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Skills 90, 70, 50, 30 -> mean 60 (the old overall-weight rule would have given about 89).
        assertThat(summary.overall().sufficientData()).isTrue();
        assertThat(summary.overall().score()).isEqualTo(60);
        assertThat(summary.overall().appliedWeight()).isNull();
        assertThat(summary.overall().scaleMin()).isEqualTo(10);
        assertThat(summary.overall().scaleMax()).isEqualTo(90);
    }

    @Test
    void aggregate_overallAveragesTheUnroundedSkillValues() {
        stubTestedSections("SPEAKING", "WRITING", "READING", "LISTENING");
        stubTemplate(
                item("READ_ALOUD", bd(1), bd(1), bd(0), bd(0), bd(0)),
                item("WRITE_ESSAY", bd(1), bd(0), bd(1), bd(0), bd(0)),
                item("MC_READING_SINGLE", bd(1), bd(0), bd(0), bd(1), bd(0)),
                item("SUMMARIZE_SPOKEN_TEXT", bd(1), bd(0), bd(0), bd(0), bd(1)));
        stubAnswers(answer("READ_ALOUD", 80), answer("READ_ALOUD", 81), answer("WRITE_ESSAY", 80),
                answer("WRITE_ESSAY", 81), answer("MC_READING_SINGLE", 80), answer("MC_READING_SINGLE", 81),
                answer("SUMMARIZE_SPOKEN_TEXT", 81));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Raw values 74.4, 74.4, 74.4, 74.8 -> mean 74.5 -> 75. The rounded scores 74, 74, 74, 75 would give 74.
        assertThat(summary.skillScores().get(Skill.SPEAKING).score()).isEqualTo(74);
        assertThat(summary.overall().score()).isEqualTo(75);
    }

    @Test
    void aggregate_usesWhicheverFormulaIsActive() {
        AppliedFormula percent = TestFormulas.percent();
        when(formulas.applied()).thenReturn(percent);
        stubTestedSections("READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 80));

        SkillScore reading = service.aggregate(ATTEMPT_ID, TENANT_ID).skillScores().get(Skill.READING);

        // 100 * 0.8 = 80, on the 0-100 scale this formula gives.
        assertThat(reading.score()).isEqualTo(80);
        assertThat(reading.scaleMin()).isZero();
        assertThat(reading.scaleMax()).isEqualTo(100);
    }

    @Test
    void aggregateBatch_readsTheFormulaOnceForTheWholeCohort() {
        UUID other = UUID.randomUUID();
        AttemptScoreContextView context =
                new AttemptScoreContextView(TEMPLATE_ID, 1, Set.of("READING"), Map.of());
        when(attemptService.getScoreContexts(Set.of(ATTEMPT_ID, other)))
                .thenReturn(Map.of(ATTEMPT_ID, context, other, context));
        when(examDefinitionService.getByPublicIds(Set.of(TEMPLATE_ID))).thenReturn(Map.of(TEMPLATE_ID,
                new ExamDefinitionResponse(TEMPLATE_ID, "T", 1, "T", "ACTIVE",
                        List.of(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0))))));

        Map<UUID, ReportScoreAggregation> results = service.aggregateBatchFromInputs(Set.of(ATTEMPT_ID, other),
                Map.of(ATTEMPT_ID, List.of(answer("MC_READING_SINGLE", 50))));

        verify(formulas, times(1)).applied();
        assertThat(results.values()).extracting(result -> result.trace().formula().versionNo()).containsOnly(1);
    }

    @Test
    void aggregate_theExamsPinnedFormulaWinsOverTheActiveOne() {
        UUID pin = UUID.randomUUID();
        when(formulas.applied(pin)).thenReturn(TestFormulas.percent());
        when(attemptService.getScoreContext(ATTEMPT_ID)).thenReturn(
                new AttemptScoreContextView(TEMPLATE_ID, 1, Set.of("READING"), Map.of(), null, pin));
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 80));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // The pinned 0-100 formula gives 80; the ACTIVE seeded one would give 10 + 80 * 0.8 = 74.
        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(80);
        verify(formulas, times(0)).applied();
    }

    @Test
    void aggregateBatch_eachExamKeepsItsPinnedFormulaAndUnpinnedOnesShareTheActiveRead() {
        UUID pinned = UUID.randomUUID();
        UUID unpinned = UUID.randomUUID();
        UUID alsoUnpinned = UUID.randomUUID();
        UUID pin = UUID.randomUUID();
        when(formulas.applied(pin)).thenReturn(TestFormulas.percent());
        AttemptScoreContextView withPin =
                new AttemptScoreContextView(TEMPLATE_ID, 1, Set.of("READING"), Map.of(), null, pin);
        AttemptScoreContextView withoutPin =
                new AttemptScoreContextView(TEMPLATE_ID, 1, Set.of("READING"), Map.of());
        when(attemptService.getScoreContexts(Set.of(pinned, unpinned, alsoUnpinned)))
                .thenReturn(Map.of(pinned, withPin, unpinned, withoutPin, alsoUnpinned, withoutPin));
        when(examDefinitionService.getByPublicIds(Set.of(TEMPLATE_ID))).thenReturn(Map.of(TEMPLATE_ID,
                new ExamDefinitionResponse(TEMPLATE_ID, "T", 1, "T", "ACTIVE",
                        List.of(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0))))));
        List<ReportScoringAnswerView> eighty = List.of(answer("MC_READING_SINGLE", 80));

        Map<UUID, ReportScoreAggregation> results = service.aggregateBatchFromInputs(
                Set.of(pinned, unpinned, alsoUnpinned),
                Map.of(pinned, eighty, unpinned, eighty, alsoUnpinned, eighty));

        assertThat(results.get(pinned).trace().formula().versionNo()).isEqualTo(2);
        assertThat(results.get(pinned).summary().skillScores().get(Skill.READING).score()).isEqualTo(80);
        assertThat(results.get(unpinned).trace().formula().versionNo()).isEqualTo(1);
        assertThat(results.get(unpinned).summary().skillScores().get(Skill.READING).score()).isEqualTo(74);
        verify(formulas, times(1)).applied(pin);
        verify(formulas, times(1)).applied();
    }

    @Test
    void aggregate_fewerThanFourSkillsTested_overallIsNull() {
        stubTestedSections("SPEAKING", "READING", "LISTENING");
        stubTemplate(item("READ_ALOUD", bd(4), bd(9), bd(0), bd(0), bd(0)));
        stubAnswers(answer("READ_ALOUD", 100));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.overall()).isNull();
    }

    /** Hand-verified against the real APEUni V5 seed table (Phase 1): RA (overall 4, speaking 9) + DI (overall 15, speaking 31). */
    @Test
    void aggregate_realV5Numbers_speakingSkillMatchesHandCalculation() {
        stubTestedSections("SPEAKING");
        stubTemplate(
                item("READ_ALOUD", bd(4), bd(9), bd(0), bd(0), bd(0)),
                item("DESCRIBE_IMAGE", bd(15), bd(31), bd(0), bd(0), bd(0)));
        stubAnswers(answer("READ_ALOUD", 100), answer("DESCRIBE_IMAGE", 50));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Σw = 9+31 = 40; Σ(w*avg/100) = 9*1 + 31*0.5 = 9+15.5 = 24.5; ratio=0.6125
        // score = 10 + 80*0.6125 = 10 + 49 = 59
        assertThat(summary.skillScores().get(Skill.SPEAKING).score()).isEqualTo(59);
    }

    @Test
    void aggregate_oneTaskTypeContributesToTwoSkills_computesEachIndependently() {
        stubTestedSections("SPEAKING", "LISTENING");
        stubTemplate(item("REPEAT_SENTENCE", bd(7), bd(16), bd(0), bd(0), bd(17)));
        stubAnswers(answer("REPEAT_SENTENCE", 100));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        // Speaking: weight 16, avgRaw 100 -> 10+80 = 90. Listening: weight 17, avgRaw 100 -> 10+80 = 90.
        assertThat(summary.skillScores().get(Skill.SPEAKING).score()).isEqualTo(90);
        assertThat(summary.skillScores().get(Skill.LISTENING).score()).isEqualTo(90);
    }

    @Test
    void aggregate_usesSelectedExaminerScoreInsteadOfAiScore() {
        stubTestedSections("READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(100), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 20, 90, "EXAMINER", 90));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(82);
    }

    @Test
    void aggregate_mixedObjectiveAndAiSelectedScoresUsesBothInputs() {
        stubTestedSections("READING");
        stubTemplate(
                item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(50), bd(0)),
                item("FILL_BLANKS_READING", bd(0), bd(0), bd(0), bd(50), bd(0)));
        stubAnswers(
                answer("MC_READING_SINGLE", 75, 75, null, 75),
                answer("FILL_BLANKS_READING", 90, 20, "AI", 90));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(76);
    }

    @Test
    void aggregate_normalizesLegacyTemplateTaskTypeAlias() {
        stubTestedSections("READING");
        stubTemplate(item("FILL_BLANKS_READING", bd(0), bd(0), bd(0), bd(100), bd(0)));
        stubAnswers(answer("FILL_IN_THE_BLANKS_DRAG_AND_DROP", 80));

        AttemptScoreSummary summary = service.aggregate(ATTEMPT_ID, TENANT_ID);

        assertThat(summary.skillScores().get(Skill.READING).score()).isEqualTo(74);
    }

    @Test
    void aggregateProvisional_countsAnAnswerWithNoChosenSourceByItsAiScore() {
        stubTestedSections("SPEAKING");
        stubTemplate(item("READ_ALOUD", bd(0), bd(100), bd(0), bd(0), bd(0)));
        stubAnswers(unselectedAiAnswer("READ_ALOUD", 50));

        ProvisionalScoreSummary provisional = service.aggregateProvisional(ATTEMPT_ID, TENANT_ID);

        assertThat(provisional.summary().skillScores().get(Skill.SPEAKING).score()).isEqualTo(50);
        assertThat(provisional.includesUnselectedAiScores()).isTrue();
        // The publishable rule is untouched: nothing is chosen, so there is nothing to report.
        assertThat(service.aggregate(ATTEMPT_ID, TENANT_ID).skillScores().get(Skill.SPEAKING).sufficientData())
                .isFalse();
    }

    @Test
    void aggregateProvisional_withEveryAnswerChosenReportsNoFallback() {
        stubTestedSections("READING");
        stubTemplate(item("MC_READING_SINGLE", bd(0), bd(0), bd(0), bd(10), bd(0)));
        stubAnswers(answer("MC_READING_SINGLE", 50));

        ProvisionalScoreSummary provisional = service.aggregateProvisional(ATTEMPT_ID, TENANT_ID);

        assertThat(provisional.summary().skillScores().get(Skill.READING).score()).isEqualTo(50);
        assertThat(provisional.includesUnselectedAiScores()).isFalse();
    }

    @Test
    void aggregateProvisional_aChosenScoreWinsOverTheAiScore() {
        stubTestedSections("SPEAKING");
        stubTemplate(item("READ_ALOUD", bd(0), bd(100), bd(0), bd(0), bd(0)));
        stubAnswers(answer("READ_ALOUD", 90, 0, "EXAMINER", 0));

        ProvisionalScoreSummary provisional = service.aggregateProvisional(ATTEMPT_ID, TENANT_ID);

        assertThat(provisional.summary().skillScores().get(Skill.SPEAKING).score()).isEqualTo(10);
        assertThat(provisional.includesUnselectedAiScores()).isFalse();
    }

}
