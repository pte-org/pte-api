package com.pte.scoring.internal.service.ai;

import com.pte.scoring.PracticeAiEvaluation;
import com.pte.scoring.PracticeScoringException;
import com.pte.scoring.PracticeScoringFailure;
import com.pte.scoring.PracticeScoringRequest;
import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.config.AiProviderProperties;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.internal.vendor.AiAnswerScorer;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.EssayScoringClient;
import com.pte.scoring.internal.vendor.SpeechScoringClient;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FR-10: with the practice AI switch off an AI-routed answer fails as AI_DISABLED (retryable) without calling any
 * scorer; objective scoring is not AI and keeps working. A missing rubric scorer is a retryable provider outage.
 */
class PracticeAiScoringServiceAiSwitchTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final String MC_SINGLE_OPTIONS =
            "[{\"text\":\"London\",\"correct\":false,\"orderIndex\":0},"
                    + "{\"text\":\"Paris\",\"correct\":true,\"orderIndex\":1}]";

    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);

    private PracticeAiScoringService service(List<AiAnswerScorer> scorers) {
        SpeechScoringClient speech = (media, ref, tenant) -> {
            throw new AssertionError("generic speech client must not run");
        };
        EssayScoringClient essay = (text, prompt) -> {
            throw new AssertionError("generic essay client must not run");
        };
        return new PracticeAiScoringService(scorers, List.of(), speech, essay,
                new ObjectiveScoringService(JsonMapper.builder().build()),
                Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC), new AiProviderProperties(),
                mock(RubricResolver.class), gate);
    }

    private static AiAnswerScorer failingScorer(String taskType) {
        return new AiAnswerScorer() {
            @Override
            public Set<String> taskTypes() {
                return Set.of(taskType);
            }

            @Override
            public AiScoreResult score(AiScoringRequest request) {
                throw new AssertionError("scorer must not run while the switch is off");
            }
        };
    }

    @Test
    void anAiRoutedAnswerFailsAsAiDisabledWithoutCallingTheScorer() {
        when(gate.isEnabled(AiCapability.PRACTICE_SCORING)).thenReturn(false);
        PracticeAiScoringService service = service(List.of(failingScorer("READ_ALOUD")));

        assertThatThrownBy(() -> service.score(new PracticeScoringRequest("READ_ALOUD", "media-1", "prompt",
                "reference", "correct", null, null, null, null, TENANT)))
                .isInstanceOfSatisfying(PracticeScoringException.class,
                        ex -> assertThat(ex.failure()).isEqualTo(PracticeScoringFailure.AI_DISABLED));
    }

    @Test
    void objectiveScoringIsNotAffectedByTheAiSwitch() {
        when(gate.isEnabled(AiCapability.PRACTICE_SCORING)).thenReturn(false);

        PracticeAiEvaluation evaluation = service(List.of()).score(new PracticeScoringRequest("MC_READING_SINGLE",
                "1", null, null, null, null, null, null, MC_SINGLE_OPTIONS, TENANT));

        assertThat(evaluation.provider()).isEqualTo("objective-scoring");
    }

    @Test
    void aMissingRubricScorerIsARetryableProviderOutage() {
        when(gate.isEnabled(AiCapability.PRACTICE_SCORING)).thenReturn(true);

        assertThatThrownBy(() -> service(List.of()).score(new PracticeScoringRequest("WRITE_ESSAY",
                "An essay body.", "prompt", "reference", "correct", null, 200, 300, null, TENANT)))
                .isInstanceOfSatisfying(PracticeScoringException.class, ex -> {
                    assertThat(ex.failure()).isEqualTo(PracticeScoringFailure.PROVIDER_UNAVAILABLE);
                    assertThat(ex.failure().isRetryable()).isTrue();
                });
    }

    @Test
    void theRubricScorerUnavailableErrorIsTransientAtTheProviderBoundary() {
        // The worker and the practice facade both throw it for a rubric task type that has no scorer.
        AiProviderException expected = new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE,
                ScoringConstants.AI_RUBRIC_SCORER_UNAVAILABLE);

        assertThat(expected.isTransient()).isTrue();
        assertThat(AiFailureReason.AI_DISABLED.isTransient()).isTrue();
    }
}
