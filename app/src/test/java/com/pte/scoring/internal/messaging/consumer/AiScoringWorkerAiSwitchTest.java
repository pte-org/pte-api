package com.pte.scoring.internal.messaging.consumer;

import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.domain.enums.AiProviderCategory;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.internal.config.AiProviderProperties;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.messaging.job.AiScoringJob;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.ai.AiScoringResultPersistenceService;
import com.pte.scoring.internal.service.objective.AnswerContentReader;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.EssayScoringClient;
import com.pte.scoring.internal.vendor.SpeechScoringClient;
import com.pte.scoring.support.EvaluationFixtures;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * FR-10: with the exam AI switch off the worker fails the answer with a retryable reason before any vendor call;
 * once the switch is back on a fresh dispatch of the same answer is scored exactly once. A rubric task type with no
 * scorer is a retryable failure, not an INTERNAL_ERROR.
 */
class AiScoringWorkerAiSwitchTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final String CUSTOM_SPEECH_TASK = "CUSTOM_SPEECH";

    private final AiEvaluationRepository repository = mock(AiEvaluationRepository.class);
    private final SpeechScoringClient speech = mock(SpeechScoringClient.class);
    private final EssayScoringClient essay = mock(EssayScoringClient.class);
    private final AiScoringResultPersistenceService persistence = mock(AiScoringResultPersistenceService.class);
    private final AnswerContentReader contentReader = mock(AnswerContentReader.class);
    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);

    private AiScoringWorker worker() {
        return new AiScoringWorker(repository, speech, essay, List.of(), persistence, Clock.fixed(NOW, ZoneOffset.UTC),
                new AiProviderProperties(), contentReader, mock(RubricResolver.class), gate,
                (tenant, session, key) -> java.util.Optional.empty());
    }

    private AiEvaluation dispatched(String taskType) {
        AiEvaluation answer = EvaluationFixtures.ai(taskType, ScoringMethod.AI_SPEECH);
        answer.markAiDispatched(NOW);
        when(repository.findByAnswerPublicId(answer.getAnswerPublicId())).thenReturn(Optional.of(answer));
        SubmittedAnswerView view = new SubmittedAnswerView(answer.getAnswerPublicId(), answer.getAttemptPublicId(),
                answer.getItemPublicId(), answer.getSessionPublicId(), answer.getTenantId(),
                answer.getExamDefinitionPublicId(), answer.getTaskType(), "payload", "reference", null, false,
                "the passage", null, null, null, null, answer.getSection(), null, null, null, null, null);
        when(contentReader.one(answer.getAnswerPublicId(), answer.getTenantId())).thenReturn(Optional.of(view));
        return answer;
    }

    private static AiScoringJob job(AiEvaluation answer) {
        return new AiScoringJob(answer.getAnswerPublicId(), answer.getAttemptPublicId(), answer.getSessionPublicId(),
                answer.getTenantId(), "AI_SPEECH", answer.getDispatchToken());
    }

    @Test
    void aSwitchedOffAnswerFailsRetryablyWithoutCallingAVendor() {
        when(gate.isEnabled(AiCapability.EXAM_SCORING)).thenReturn(false);
        AiEvaluation answer = dispatched(CUSTOM_SPEECH_TASK);

        worker().onAiScoringJob(job(answer));

        ArgumentCaptor<AiFailureReason> reason = ArgumentCaptor.forClass(AiFailureReason.class);
        verify(persistence).markScoringFailed(eq(answer.getAnswerPublicId()), eq(answer.getAttemptPublicId()),
                eq(answer.getTenantId()), eq(answer.getSessionPublicId()), eq(answer.getDispatchToken()),
                reason.capture());
        assertThat(reason.getValue()).isEqualTo(AiFailureReason.AI_DISABLED);
        assertThat(reason.getValue().isTransient()).isTrue();
        verifyNoInteractions(speech, essay);
        verify(persistence, never()).persistAiScore(any(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void afterTheSwitchIsBackOnTheNextDispatchIsScoredOnce() {
        when(gate.isEnabled(AiCapability.EXAM_SCORING)).thenReturn(false, true);
        when(speech.score(anyString(), anyString(), any(UUID.class))).thenReturn(
                new AiScoreResult(65, Map.of(), "speech stub", AiProviderCategory.STUB, "STUB", null, null));
        AiEvaluation answer = dispatched(CUSTOM_SPEECH_TASK);
        AiScoringWorker worker = worker();

        worker.onAiScoringJob(job(answer));
        verify(persistence, never()).persistAiScore(any(), any(), any(), any(), anyLong(), any());

        long retryToken = answer.markAiDispatched(NOW.plusSeconds(60));
        worker.onAiScoringJob(new AiScoringJob(answer.getAnswerPublicId(), answer.getAttemptPublicId(),
                answer.getSessionPublicId(), answer.getTenantId(), "AI_SPEECH", retryToken));

        verify(persistence, times(1)).persistAiScore(eq(answer.getAnswerPublicId()), eq(answer.getAttemptPublicId()),
                eq(answer.getTenantId()), eq(answer.getSessionPublicId()), eq(retryToken), any(AiScoreResult.class));
    }

    @Test
    void aRubricTaskTypeWithoutAScorerIsARetryableFailureNotAnInternalError() {
        when(gate.isEnabled(AiCapability.EXAM_SCORING)).thenReturn(true);
        String rubricTask = ScoringConstants.RUBRIC_SCORED_TASK_TYPES.stream().sorted().findFirst().orElseThrow();
        AiEvaluation answer = dispatched(rubricTask);

        worker().onAiScoringJob(job(answer));

        ArgumentCaptor<AiFailureReason> reason = ArgumentCaptor.forClass(AiFailureReason.class);
        verify(persistence).markScoringFailed(any(), any(), any(), any(), anyLong(), reason.capture());
        assertThat(reason.getValue().isTransient()).isTrue();
        verifyNoInteractions(speech, essay);
    }
}
