package com.pte.scoring.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.itembank.TaskRuntimeProfileDescriptor;
import com.pte.itembank.TaskRuntimeProfileRegistry;
import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.enums.ScoringAnswerStatus;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-03 / H4 companion: a skipped or blank OBJECTIVE answer (null/blank payload) is scored 0 by rule when scoring
 * ingests it, exactly like a blank AI answer and a missing answer already count as 0. That keeps the new
 * {@code OBJECTIVE_NOT_SCORED} blocker limited to answers that have a payload and could not be scored: a blank answer
 * never leaves a PENDING objective row behind, even when the objective scorer cannot handle empty input.
 * An answer with a payload that the scorer cannot score stays PENDING (existing behaviour, covered in
 * {@code ScoringIngestServiceTest}).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ScoringIngestServiceBlankObjectiveTest {

    @Mock
    private AttemptService attemptService;
    @Mock
    private AiEvaluationRepository evaluationRepository;
    @Mock
    private ObjectiveScoringService objectiveScoringService;

    private ScoringIngestService service;

    @BeforeEach
    void setUp() {
        service = new ScoringIngestService(attemptService, evaluationRepository, objectiveScoringService,
                com.pte.TestClocks.fixed());
        when(objectiveScoringService.supports(ScoringMethod.OBJECTIVE)).thenReturn(true);
        when(objectiveScoringService.scoreWithVersion(any(), any())).thenThrow(new IllegalStateException("cannot score empty input"));
        when(evaluationRepository.findByAnswerPublicId(any())).thenReturn(Optional.empty());
    }

    @Test
    void blankObjectiveAnswersAreScoredZeroEvenWhenTheScorerRejectsEmptyInput() {
        UUID sessionId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        when(attemptService.getSubmittedAnswersForSession(sessionId, tenantId)).thenReturn(List.of(
                view(sessionId, tenantId, "MC_READING_SINGLE", null),
                view(sessionId, tenantId, "MC_READING_MULTIPLE", ""),
                view(sessionId, tenantId, "RE_ORDER_PARAGRAPHS", "   ")));
        ArgumentCaptor<AiEvaluation> saved = ArgumentCaptor.forClass(AiEvaluation.class);

        service.ingestForSession(sessionId, tenantId);

        verify(evaluationRepository, org.mockito.Mockito.times(3)).save(saved.capture());
        assertThat(saved.getAllValues()).allSatisfy(evaluation -> {
            assertThat(evaluation.getStatus()).isEqualTo(ScoringAnswerStatus.SCORED);
            assertThat(evaluation.getScore()).isZero();
        });
    }

    @Test
    void anObjectiveAnswerWithAPayloadThatCannotBeScoredStaysPending() {
        UUID sessionId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        when(attemptService.getSubmittedAnswersForSession(sessionId, tenantId)).thenReturn(List.of(
                view(sessionId, tenantId, "MC_READING_SINGLE", "{\"selected\":[\"x\"]}")));
        ArgumentCaptor<AiEvaluation> saved = ArgumentCaptor.forClass(AiEvaluation.class);

        service.ingestForSession(sessionId, tenantId);

        verify(evaluationRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(ScoringAnswerStatus.PENDING);
    }

    private static SubmittedAnswerView view(UUID sessionId, UUID tenantId, String taskType, String payload) {
        TaskRuntimeProfileDescriptor runtime = TaskRuntimeProfileRegistry.descriptorFor(taskType);
        return new SubmittedAnswerView(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), sessionId, tenantId,
                UUID.randomUUID(), taskType, payload, null, null, false, null, null, null, null, null, "READING",
                runtime, null, null, null, null);
    }
}
