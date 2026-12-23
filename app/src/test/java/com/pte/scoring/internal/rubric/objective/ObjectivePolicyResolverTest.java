package com.pte.scoring.internal.rubric.objective;

import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.support.SubmittedAnswerFixtures;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Which policy scores an answer: the pinned version's, else the ACTIVE one's, else the default. */
class ObjectivePolicyResolverTest {

    private static final String MCM = "MC_READING_MULTIPLE";
    private static final String MULTIPLE = "[{\"text\":\"a\",\"correct\":true,\"orderIndex\":0},"
            + "{\"text\":\"b\",\"correct\":true,\"orderIndex\":1},"
            + "{\"text\":\"c\",\"correct\":false,\"orderIndex\":2}]";

    private final RubricResolver rubrics = mock(RubricResolver.class);
    private final RubricCatalog catalog = CATALOG;
    private final ObjectivePolicyResolver resolver = new ObjectivePolicyResolver(rubrics, catalog);

    private static final ObjectiveRulePolicy ALL_OR_NOTHING = new ObjectiveRulePolicy(
            ObjectiveRulePolicy.Credit.ALL_OR_NOTHING, ObjectiveRulePolicy.DEFAULT.rightPoints(),
            ObjectiveRulePolicy.DEFAULT.wrongPoints(), false,
            ObjectiveRulePolicy.WordOrder.IN_ORDER);

    private EffectiveRubric rubricWith(ObjectiveRulePolicy policy) {
        return new EffectiveRubric(CATALOG.find(MCM).orElseThrow(),
                new RubricParameters(null, Map.of(), "1").withObjectiveRule(policy));
    }

    @Test
    void aPinnedVersionScoresWithItsOwnPolicyAndIsReadOnce() {
        UUID pin = UUID.randomUUID();
        when(rubrics.resolve(pin, MCM)).thenReturn(rubricWith(ALL_OR_NOTHING));

        assertThat(resolver.forVersion(pin, MCM)).isEqualTo(ALL_OR_NOTHING);
        assertThat(resolver.forVersion(pin, MCM)).isEqualTo(ALL_OR_NOTHING);
        verify(rubrics, times(1)).resolve(pin, MCM);
    }

    @Test
    void noPinMeansTheActiveVersion() {
        UUID active = UUID.randomUUID();
        when(rubrics.activeVersionPublicId()).thenReturn(active);
        when(rubrics.resolve(active, MCM)).thenReturn(rubricWith(ALL_OR_NOTHING));

        assertThat(resolver.forVersion(null, MCM)).isEqualTo(ALL_OR_NOTHING);
    }

    @Test
    void aTaskTypeTheCatalogDoesNotKnowKeepsTheDefault() {
        assertThat(resolver.forVersion(UUID.randomUUID(), "MC_READING_MULTIPLE_PLUS"))
                .isEqualTo(ObjectiveRulePolicy.DEFAULT);
        verify(rubrics, never()).resolve(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void theScoringServiceScoresWithThePinnedPolicy() {
        UUID pin = UUID.randomUUID();
        when(rubrics.resolve(pin, MCM)).thenReturn(rubricWith(ALL_OR_NOTHING));
        ObjectiveScoringService scoring = new ObjectiveScoringService(JsonMapper.builder().build(), resolver);
        var partlyRight = SubmittedAnswerFixtures.answer(MCM, MULTIPLE, "0");

        assertThat(scoring.scoreWithVersion(partlyRight, pin)).isZero();
        assertThat(new ObjectiveScoringService(JsonMapper.builder().build()).scoreWithVersion(partlyRight, pin))
                .isEqualTo(50);
    }
}
