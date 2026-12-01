package com.pte.scoring.internal.service.ai;

import com.pte.scoring.PracticeAiEvaluation;
import com.pte.scoring.PracticeScoringRequest;
import com.pte.scoring.domain.enums.AiProviderCategory;
import com.pte.scoring.internal.config.AiProviderProperties;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.rubric.catalog.RubricCatalogImpl;
import com.pte.scoring.internal.rubric.service.ResolvedRubric;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiAnswerScorer;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.audioscoring.PracticeAudioScorer;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import com.pte.shared.ai.AiCapabilityGate;

import static org.mockito.Mockito.mock;
import com.pte.shared.ai.AiCapabilityGate;

import static org.mockito.Mockito.when;

/**
 * Practice speaking goes to whoever the admin bound to it (the model that hears the recording, with the ACTIVE rubric,
 * or Azure), then to its backup, which may be the other kind; unbound, the model hears it; writing never does.
 */
class PracticeAudioScorerRoutingTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-11T10:00:00Z"), ZoneOffset.UTC);
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ACTIVE_VERSION = UUID.randomUUID();
    private static final RubricCatalog CATALOG = new RubricCatalogImpl();

    private final AtomicReference<String> scoredBy = new AtomicReference<>();
    private final AtomicReference<AiScoringRequest> heard = new AtomicReference<>();
    private boolean modelFails;

    private static final AiConnection AZURE = new AiConnection(null, "Azure", AiProviderKind.AZURE_SPEECH, null,
            "southeastasia", "az", null);
    private static final AiConnection MODEL = new AiConnection(null, "Gateway", AiProviderKind.OPENAI_COMPATIBLE,
            "https://gw.example/v1", null, "k", "audio-model");

    @Test
    void practiceSpeechIsHeardByTheModelWithTheActiveRubric() {
        PracticeAiEvaluation evaluation = service(PracticeSpeechRouter.unbound())
                .score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(scoredBy.get()).isEqualTo("audio");
        assertThat(heard.get().rubric()).isNotNull();
        assertThat(heard.get().rubricVersionPublicId()).isEqualTo(ACTIVE_VERSION);
        assertThat(evaluation.provider()).isEqualTo("audio");
    }

    @Test
    void azureStaysAvailableForPracticeSpeech() {
        service(bound(AZURE, null)).score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(scoredBy.get()).isEqualTo("azure");
    }

    @Test
    void aFailingAudioModelFallsBackToAzure() {
        modelFails = true;
        List<String> reported = new ArrayList<>();

        service(bound(MODEL, AZURE, reported)).score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(scoredBy.get()).isEqualTo("azure");
        assertThat(reported).containsExactly("PRACTICE_SCORING_AUDIO:FALLBACK_USED:PROVIDER_UNAVAILABLE");
    }

    @Test
    void writingIsNeverSentToTheAudioScorer() {
        service(PracticeSpeechRouter.unbound()).score(request(ScoringConstants.TASK_TYPE_WRITE_ESSAY));

        assertThat(scoredBy.get()).isEqualTo("azure");
    }

    private static PracticeSpeechRouter bound(AiConnection main, AiConnection backup) {
        return bound(main, backup, new ArrayList<>());
    }

    private static PracticeSpeechRouter bound(AiConnection main, AiConnection backup, List<String> reported) {
        AiBinding binding = new AiBinding(AiFeature.PRACTICE_SCORING_AUDIO, main, backup, 1);
        return new PracticeSpeechRouter(
                feature -> feature == AiFeature.PRACTICE_SCORING_AUDIO ? Optional.of(binding) : Optional.empty(),
                (feature, outcome, code) -> reported.add(feature + ":" + outcome + ":" + code));
    }

    private PracticeAiScoringService service(PracticeSpeechRouter router) {
        AiProviderProperties properties = new AiProviderProperties();
        AiAnswerScorer examScorer = new AiAnswerScorer() {
            @Override
            public Set<String> taskTypes() {
                return Set.of(ScoringConstants.TASK_TYPE_READ_ALOUD, ScoringConstants.TASK_TYPE_WRITE_ESSAY);
            }

            @Override
            public AiScoreResult score(AiScoringRequest request) {
                scoredBy.set("azure");
                return result("azure");
            }
        };
        PracticeAudioScorer audioScorer = new PracticeAudioScorer() {
            @Override
            public Set<String> taskTypes() {
                return Set.of(ScoringConstants.TASK_TYPE_READ_ALOUD, ScoringConstants.TASK_TYPE_WRITE_ESSAY);
            }

            @Override
            public AiScoreResult score(AiScoringRequest request) {
                if (modelFails) {
                    throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, "down");
                }
                scoredBy.set("audio");
                heard.set(request);
                return result("audio");
            }
        };
        return new PracticeAiScoringService(List.of(examScorer), List.of(audioScorer),
                (media, ref, tenant) -> result("generic"), (text, prompt) -> result("generic"),
                new ObjectiveScoringService(JsonMapper.builder().build()), CLOCK, properties, activeRubric(),
                capability -> true, router);
    }

    private static AiScoreResult result(String provider) {
        return new AiScoreResult(80, Map.of("CONTENT", 3), "ok", AiProviderCategory.REAL, provider, "m", null,
                "words", "{}", false, ACTIVE_VERSION);
    }

    private static RubricResolver activeRubric() {
        RubricResolver resolver = mock(RubricResolver.class);
        when(resolver.resolveActiveVersion(anyString())).thenAnswer(call -> {
            String taskType = call.getArgument(0);
            return new ResolvedRubric(ACTIVE_VERSION, new EffectiveRubric(CATALOG.find(taskType).orElseThrow(),
                    CATALOG.defaultParameters(taskType)));
        });
        return resolver;
    }

    private static PracticeScoringRequest request(String taskType) {
        return new PracticeScoringRequest(taskType, UUID.randomUUID().toString(), "prompt", "reference", "correct",
                null, null, null, null, TENANT);
    }
}
