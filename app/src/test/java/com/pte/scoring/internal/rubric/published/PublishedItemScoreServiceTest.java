package com.pte.scoring.internal.rubric.published;

import com.pte.assessment.ExamDefinitionService;
import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.formula.ItemFormulaJson;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.editTask;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What the public page is told about the ACTIVE rubric, and the scores it gets for made-up points. */
class PublishedItemScoreServiceTest {

    private static final String DI = "DESCRIBE_IMAGE";
    /** Content alone, out of 6. */
    private static final List<FormulaBlock> CONTENT_ONLY = List.of(variable("score:CONTENT"), operator("/"),
            number("6"), operator("*"), number("100"));

    private final ScoringRubricVersionRepository versions = mock(ScoringRubricVersionRepository.class);
    private final PublishedItemScoreService service = new PublishedItemScoreService(versions,
            new RubricResolver(versions, CATALOG, CODEC, mock(ExamDefinitionService.class), org.mockito.Mockito.mock(com.pte.session.SessionService.class)));

    private void activate() {
        String parameters = editTask(DI, task -> {
            ItemFormulaJson.encode(task.putArray(RubricConstants.PARAM_ITEM_FORMULA), CONTENT_ONLY);
            task.put(RubricConstants.PARAM_ITEM_ROUNDING, "HALF_DOWN");
        });
        ScoringRubricVersion version = mock(ScoringRubricVersion.class);
        when(version.getParameters()).thenReturn(parameters);
        when(versions.findByStatus(RubricVersionStatus.ACTIVE)).thenReturn(Optional.of(version));
    }

    @Test
    void theRulesCarryEachTraitScoredTaskTypesMaximaGatesFormulaAndRounding() {
        activate();

        List<PublishedItemRule> rules = service.rules();

        assertThat(rules).extracting(PublishedItemRule::taskType).contains(DI, "READ_ALOUD")
                .doesNotContain("MC_READING_SINGLE");
        PublishedItemRule image = rule(rules, DI);
        assertThat(image.formula()).isEqualTo(CONTENT_ONLY);
        assertThat(image.rounding()).isEqualTo(ScoreRounding.HALF_DOWN);
        assertThat(image.traits().get(0)).isEqualTo(new PublishedItemRule.Trait("CONTENT", 6, true));
        PublishedItemRule readAloud = rule(rules, "READ_ALOUD");
        assertThat(readAloud.formula()).isNull();
        assertThat(readAloud.traits().get(0).max()).isNull();
    }

    @Test
    void samplesAreScoredWithTheFormulaInForceAndItsGates() {
        activate();

        List<PublishedItemScore> scores = service.score(new PublishedItemScoreRequest(List.of(
                item(DI, Map.of("CONTENT", 4, "PRONUNCIATION", 0, "ORAL_FLUENCY", 0), null),
                item(DI, Map.of("CONTENT", 0, "PRONUNCIATION", 5, "ORAL_FLUENCY", 5), null),
                item("READ_ALOUD", Map.of("CONTENT", 10, "PRONUNCIATION", 0, "ORAL_FLUENCY", 0), 10))));

        assertThat(scores).containsExactly(new PublishedItemScore(DI, 67, null),
                new PublishedItemScore(DI, 0, "CONTENT"), new PublishedItemScore("READ_ALOUD", 50, null));
    }

    @Test
    void anUnknownTaskTypeAndAMissingActiveVersionAreRefused() {
        assertThatThrownBy(service::rules).hasMessageContaining(RubricConstants.RUBRIC_VERSION_NO_ACTIVE);
        activate();
        assertThatThrownBy(() -> service.score(new PublishedItemScoreRequest(List.of(item("NOPE", Map.of(), null)))))
                .hasMessageContaining(RubricConstants.RUBRIC_TASK_TYPE_UNKNOWN);
    }

    private static PublishedItemScoreRequest.Item item(String taskType, Map<String, Integer> scores, Integer words) {
        return new PublishedItemScoreRequest.Item(taskType, scores, words);
    }

    private static PublishedItemRule rule(List<PublishedItemRule> rules, String taskType) {
        return rules.stream().filter(rule -> rule.taskType().equals(taskType)).findFirst().orElseThrow();
    }
}
