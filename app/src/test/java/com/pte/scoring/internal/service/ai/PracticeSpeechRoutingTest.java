package com.pte.scoring.internal.service.ai;

import com.pte.scoring.PracticeAiEvaluation;
import com.pte.scoring.PracticeScoringRequest;
import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.domain.enums.AiProviderCategory;
import com.pte.scoring.internal.config.AiProviderProperties;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.rubric.catalog.RubricCatalogImpl;
import com.pte.scoring.internal.rubric.service.ResolvedRubric;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.internal.vendor.AiAnswerScorer;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.scoring.internal.vendor.feedback.PracticeFeedbackWriter;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Practice speaking is scored as in the exam: the Azure bound to it (or the exam's) hears it and the practice scoring
 * model keeps its own binding to read the transcript. Feedback is added after the scores.
 */
class PracticeSpeechRoutingTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC);
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ACTIVE_VERSION = UUID.randomUUID();
    private static final RubricCatalog CATALOG = new RubricCatalogImpl();
    private static final AiConnection AZURE = new AiConnection(null, "Azure", AiProviderKind.AZURE_SPEECH, null,
            "southeastasia", "az", null);
    private static final AiConnection BACKUP_AZURE = new AiConnection(null, "Azure backup",
            AiProviderKind.AZURE_SPEECH, null, "eastus", "az2", null);

    private final AtomicReference<AiConnection> pinnedModel = new AtomicReference<>();
    private final AtomicReference<AiConnection> pinnedAzure = new AtomicReference<>();
    private final AtomicInteger examCalls = new AtomicInteger();
    private int failuresLeft;

    @Test
    void unboundPracticeSpeechIsScoredByTheExamScorers() {
        PracticeAiEvaluation evaluation = service(PracticeSpeechRouter.unbound(), null)
                .score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(evaluation.provider()).isEqualTo("exam");
        assertThat(pinnedModel.get()).isNull();
        assertThat(pinnedAzure.get()).isNull();
    }

    @Test
    void anAzureBindingIsTheAzureThatHears() {
        service(bound(AZURE, null, new ArrayList<>()), null).score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(pinnedAzure.get()).isEqualTo(AZURE);
        assertThat(pinnedModel.get()).isNull();
    }

    @Test
    void aFailingMainConnectionFallsBackToTheBackup() {
        failuresLeft = 1;
        List<String> reported = new ArrayList<>();

        service(bound(AZURE, BACKUP_AZURE, reported), null).score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(examCalls).hasValue(2);
        assertThat(pinnedAzure.get()).isEqualTo(BACKUP_AZURE);
        assertThat(reported).containsExactly("PRACTICE_SCORING_AUDIO:FALLBACK_USED:PROVIDER_UNAVAILABLE");
    }

    @Test
    void feedbackIsWrittenAfterTheScoresWithTheActiveRubric() {
        PracticeFeedbackWriter writer = mock(PracticeFeedbackWriter.class);
        AtomicReference<AiConnection> pinnedWhileWriting = new AtomicReference<>();
        when(writer.complete(any(), any())).thenAnswer(call -> {
            pinnedWhileWriting.set(SpeechConnectionScope.pinned(AiProviderKind.OPENAI_COMPATIBLE)
                    .map(SpeechConnectionScope.Pinned::connection).orElse(null));
            AiScoringRequest request = call.getArgument(0);
            assertThat(request.rubricVersionPublicId()).isEqualTo(ACTIVE_VERSION);
            return result("exam", "written feedback");
        });

        PracticeAiEvaluation evaluation = service(bound(AZURE, null, new ArrayList<>()), writer)
                .score(request(ScoringConstants.TASK_TYPE_READ_ALOUD));

        assertThat(evaluation.feedback()).isEqualTo("written feedback");
        assertThat(evaluation.rawScore()).isEqualTo(80);
        // No model is pinned: the feedback model is the practice scoring model's own binding.
        assertThat(pinnedWhileWriting.get()).isNull();
    }

    @Test
    void writingNeverGoesThroughThePracticeSpeakingBinding() {
        PracticeFeedbackWriter writer = mock(PracticeFeedbackWriter.class);

        service(bound(AZURE, null, new ArrayList<>()), writer).score(request(ScoringConstants.TASK_TYPE_WRITE_ESSAY));

        assertThat(pinnedAzure.get()).isNull();
        verify(writer, never()).complete(any(), any());
    }

    private static PracticeSpeechRouter bound(AiConnection main, AiConnection backup, List<String> reported) {
        AiBinding binding = new AiBinding(AiFeature.PRACTICE_SCORING_AUDIO, main, backup, 1);
        return new PracticeSpeechRouter(
                feature -> feature == AiFeature.PRACTICE_SCORING_AUDIO ? Optional.of(binding) : Optional.empty(),
                (feature, outcome, code) -> reported.add(feature + ":" + outcome + ":" + code));
    }

    private PracticeAiScoringService service(PracticeSpeechRouter router, PracticeFeedbackWriter writer) {
        AiAnswerScorer examScorer = new AiAnswerScorer() {
            @Override
            public Set<String> taskTypes() {
                return Set.of(ScoringConstants.TASK_TYPE_READ_ALOUD, ScoringConstants.TASK_TYPE_WRITE_ESSAY);
            }

            @Override
            public AiScoreResult score(AiScoringRequest request) {
                examCalls.incrementAndGet();
                pinnedModel.set(SpeechConnectionScope.pinned(AiProviderKind.OPENAI_COMPATIBLE)
                        .map(SpeechConnectionScope.Pinned::connection).orElse(null));
                pinnedAzure.set(SpeechConnectionScope.pinned(AiProviderKind.AZURE_SPEECH)
                        .map(SpeechConnectionScope.Pinned::connection).orElse(null));
                if (failuresLeft > 0) {
                    failuresLeft--;
                    throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, "down");
                }
                return result("exam", "ok");
            }
        };
        return new PracticeAiScoringService(List.of(examScorer), writer,
                (media, ref, tenant) -> result("generic", "ok"), (text, prompt) -> result("generic", "ok"),
                new ObjectiveScoringService(JsonMapper.builder().build()), CLOCK, new AiProviderProperties(),
                activeRubric(), capability -> true, router);
    }

    private static AiScoreResult result(String provider, String feedback) {
        return new AiScoreResult(80, Map.of("CONTENT", 3), feedback, AiProviderCategory.REAL, provider, "m", null,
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
