package com.pte.practice.internal.service.mocktest;

import com.pte.practice.internal.dto.response.mocktest.PracticeEstimatedScoresResponse;
import com.pte.practice.internal.service.mocktest.PracticeScoreEstimator.ItemOutcome;
import com.pte.practice.internal.service.mocktest.PracticeScoreEstimator.ScoredItem;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.formula.TestFormulas;
import com.pte.reporting.internal.service.aggregation.AggregationCore;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PracticeScoreEstimatorTest {

    private final PracticeScoreEstimator estimator = new PracticeScoreEstimator(TestFormulas.seededProvider());

    private static ExamDefinitionItemResponse template(String type, String section, double overall, double speaking,
            double reading) {
        return new ExamDefinitionItemResponse(type, section, 1, 1, 1, 0, 0, "AI", BigDecimal.valueOf(overall),
                BigDecimal.valueOf(speaking), BigDecimal.ZERO, BigDecimal.valueOf(reading), BigDecimal.ZERO);
    }

    private final List<ExamDefinitionItemResponse> templateItems = List.of(
            template("READ_ALOUD", "SPEAKING", 2, 3, 0),
            template("REPEAT_SENTENCE", "SPEAKING", 1, 1, 0),
            template("MC_READING_SINGLE", "READING", 1, 0, 1));

    /** One task type per skill: speaking, writing, reading, listening. */
    private final List<ExamDefinitionItemResponse> fourSkills = List.of(
            weighted("READ_ALOUD", "SPEAKING", 3, 0, 0, 0),
            weighted("WRITE_ESSAY", "WRITING", 0, 2, 0, 0),
            weighted("MC_READING_SINGLE", "READING", 0, 0, 5, 0),
            weighted("SUMMARIZE_SPOKEN_TEXT", "LISTENING", 0, 0, 0, 4));

    private static ExamDefinitionItemResponse weighted(String type, String section, int speaking, int writing,
            int reading, int listening) {
        return new ExamDefinitionItemResponse(type, section, 1, 1, 1, 0, 0, "AI", BigDecimal.ONE,
                BigDecimal.valueOf(speaking), BigDecimal.valueOf(writing), BigDecimal.valueOf(reading),
                BigDecimal.valueOf(listening));
    }

    private static List<ScoredItem> allAt(int speaking, int writing, int reading, int listening) {
        return List.of(ScoredItem.scored("READ_ALOUD", speaking), ScoredItem.scored("WRITE_ESSAY", writing),
                ScoredItem.scored("MC_READING_SINGLE", reading),
                ScoredItem.scored("SUMMARIZE_SPOKEN_TEXT", listening));
    }

    @Test
    void fullMarksGiveNinetyAndZeroGivesTen() {
        var full = estimator.estimate(allAt(100, 100, 100, 100), fourSkills);
        assertThat(full.overall()).isEqualTo(90);
        assertThat(full.speaking()).isEqualTo(90);
        assertThat(full.scales()).containsOnlyKeys("overall", "speaking", "writing", "reading", "listening");
        assertThat(full.scales().get("overall")).isEqualTo(new ScoreRange(10, 90));

        var zero = estimator.estimate(allAt(0, 0, 0, 0), fourSkills);
        assertThat(zero.overall()).isEqualTo(10);
    }

    @Test
    void aTemplateMissingASkillGivesNoOverallAndNoScaleForIt() {
        var result = estimator.estimate(List.of(ScoredItem.scored("READ_ALOUD", 100),
                ScoredItem.scored("REPEAT_SENTENCE", 100), ScoredItem.scored("MC_READING_SINGLE", 100)), templateItems);
        assertThat(result.overall()).isNull();
        assertThat(result.speaking()).isEqualTo(90);
        assertThat(result.scales()).containsOnlyKeys("speaking", "reading");
    }

    @Test
    void theOverallScaleOfAListMatchesTheOneOfTheReview() {
        var formula = estimator.currentFormula();

        assertThat(estimator.overallScale(formula, fourSkills))
                .isEqualTo(estimator.estimate(allAt(1, 2, 3, 4), fourSkills).scales().get("overall"));
        assertThat(estimator.overallScale(formula, templateItems)).isNull();
    }

    @Test
    void theEstimateFollowsTheActiveFormula() {
        var percent = new PracticeScoreEstimator(TestFormulas.provider(TestFormulas.percent()));

        var result = percent.estimate(allAt(80, 60, 40, 20), fourSkills);

        assertThat(result.speaking()).isEqualTo(80);
        assertThat(result.overall()).isEqualTo(50);
        assertThat(result.scales().get("overall")).isEqualTo(new ScoreRange(0, 100));
        assertThat(percent.overall(percent.currentFormula(), allAt(80, 60, 40, 20), fourSkills)).isEqualTo(50);
    }

    @Test
    void theEstimateMatchesTheExamScoringForTheSameAverages() {
        var estimate = estimator.estimate(allAt(81, 67, 55, 43), fourSkills);

        var exam = AggregationCore.simulate(fourSkills, Map.of("READ_ALOUD", BigDecimal.valueOf(81),
                "WRITE_ESSAY", BigDecimal.valueOf(67), "MC_READING_SINGLE", BigDecimal.valueOf(55),
                "SUMMARIZE_SPOKEN_TEXT", BigDecimal.valueOf(43)),
                AggregationCore.basis(fourSkills, TestFormulas.seeded()));

        assertThat(List.of(estimate.speaking(), estimate.writing(), estimate.reading(), estimate.listening()))
                .containsExactly(exam.skills().get(Skill.SPEAKING).score(), exam.skills().get(Skill.WRITING).score(),
                        exam.skills().get(Skill.READING).score(), exam.skills().get(Skill.LISTENING).score());
        assertThat(estimate.overall()).isEqualTo(exam.overall().score());
    }

    @Test
    void weightsDecideTheSkillScoreAndTaskTypesAreAveraged() {
        // Speaking: READ_ALOUD avg (100+50)/2 = 75 with weight 3, REPEAT_SENTENCE 0 with weight 1
        // ratio = (3*0.75 + 1*0) / 4 = 0.5625 -> 10 + 80 * 0.5625 = 55
        var result = estimator.estimate(List.of(ScoredItem.scored("READ_ALOUD", 100), ScoredItem.scored("READ_ALOUD", 50),
                ScoredItem.scored("REPEAT_SENTENCE", 0)), templateItems);
        assertThat(result.speaking()).isEqualTo(55);
        assertThat(result.reading()).isNull();
    }

    @Test
    void skippedItemsCountAsZeroAndAreReported() {
        var result = estimator.estimate(List.of(ScoredItem.scored("READ_ALOUD", 100),
                ScoredItem.of("READ_ALOUD", ItemOutcome.MISSING)), templateItems);
        assertThat(result.skippedItemCount()).isEqualTo(1);
        // avg 50 -> 10 + 80 * 0.5 = 50 for the only weighted type
        assertThat(result.speaking()).isEqualTo(50);
    }

    @Test
    void scoringItemsMakeTheEstimatePendingAndFailedOnesAreExcluded() {
        PracticeEstimatedScoresResponse result = estimator.estimate(List.of(ScoredItem.scored("READ_ALOUD", 80),
                ScoredItem.of("REPEAT_SENTENCE", ItemOutcome.SCORING), ScoredItem.of("MC_READING_SINGLE", ItemOutcome.FAILED)),
                templateItems);
        assertThat(result.pending()).isTrue();
        assertThat(result.excludedItemCount()).isEqualTo(1);
        assertThat(result.reading()).isNull();
        assertThat(result.speaking()).isEqualTo(74);
    }
}
