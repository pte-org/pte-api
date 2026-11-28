package com.pte.scoring.internal.service.review;

import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.repository.ExaminerEvaluationRepository;
import com.pte.scoring.internal.repository.GradingAssignmentRepository;
import com.pte.scoring.internal.service.ai.AiScoreDetailQueryService;
import com.pte.scoring.internal.service.ai.AiScoringDispatcher;
import com.pte.scoring.internal.service.grading.SessionGradingGateway;
import com.pte.scoring.internal.service.selection.ScoreSelectionReader;
import com.pte.scoring.support.EvaluationFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * FR-03 / H4: an OBJECTIVE answer that reached scoring (so it was submitted and ingested) but has no score yet blocks
 * publication with reason {@code OBJECTIVE_NOT_SCORED}. Ingest scores blank objective answers by rule (see
 * {@code ScoringIngestServiceBlankObjectiveTest}), so a row that is still unscored is a real answer the host must
 * score again. Scored answers (including a score of 0) and task types without any scoring rule never block.
 *
 * <p>Replaces the old contract pinned by
 * {@code ScoringReviewReadQueryServiceTest.reportInputs_excludeUnscoredObjectiveWithoutBlockingPublication}, which the
 * implementer must update (contract change approved in the plan validation, not a weakening).
 */
@ExtendWith(MockitoExtension.class)
class ScoringReviewReadQueryServiceObjectiveNotScoredTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    @Mock
    private AiEvaluationRepository answerRepository;
    @Mock
    private ExaminerEvaluationRepository examinerScoreRepository;
    @Mock
    private GradingAssignmentRepository assignmentRepository;
    @Mock
    private SessionGradingGateway gateway;
    @Mock
    private ScoreSelectionReader selectionReader;
    @Mock
    private AiScoreDetailQueryService aiDetails;
    @Mock
    private AiScoringDispatcher dispatcher;

    private ScoringReviewReadQueryService service;

    @BeforeEach
    void setUp() {
        lenient().when(selectionReader.forSession(sessionId, tenantId)).thenReturn(Map.of());
        service = new ScoringReviewReadQueryService(answerRepository, examinerScoreRepository,
                assignmentRepository, gateway, selectionReader, aiDetails, dispatcher,
                new ReportTraitReader(tools.jackson.databind.json.JsonMapper.builder().build()));
        lenient().when(examinerScoreRepository.findSubmittedBySession(tenantId, sessionId)).thenReturn(List.of());
    }

    private AiEvaluation objective(String taskType) {
        return EvaluationFixtures.ai(tenantId, sessionId, attemptId, UUID.randomUUID(), taskType,
                ScoringMethod.OBJECTIVE, "READING");
    }

    @Test
    void anObjectiveAnswerWithoutAScoreBlocksPublicationWithTheObjectiveReason() {
        AiEvaluation unscored = objective("MC_READING_SINGLE");
        when(answerRepository.findByAttemptPublicIdAndTenantId(attemptId, tenantId)).thenReturn(List.of(unscored));

        var input = service.findReportInputsForAttempt(tenantId, attemptId).getFirst();

        assertThat(input.publishable()).isFalse();
        assertThat(input.blockingReason()).isEqualTo("OBJECTIVE_NOT_SCORED");
        assertThat(input.selectedScore()).isNull();
        assertThat(input.attemptPublicId()).isEqualTo(attemptId);
        assertThat(input.taskType()).isEqualTo("MC_READING_SINGLE");
        assertThat(input.section()).isEqualTo("READING");
    }

    @Test
    void aScoredObjectiveAnswerStillPublishesIncludingAZero() {
        AiEvaluation zero = objective("MC_READING_SINGLE");
        zero.markScored(0, Instant.now());
        AiEvaluation full = objective("RE_ORDER_PARAGRAPHS");
        full.markScored(100, Instant.now());
        when(answerRepository.findByAttemptPublicIdAndTenantId(attemptId, tenantId)).thenReturn(List.of(zero, full));

        var inputs = service.findReportInputsForAttempt(tenantId, attemptId);

        assertThat(inputs).hasSize(2).allSatisfy(input -> {
            assertThat(input.publishable()).isTrue();
            assertThat(input.blockingReason()).isNull();
        });
    }

    @Test
    void anAnswerWithNoScoringRuleNeverBlocks() {
        AiEvaluation unscorable = EvaluationFixtures.ai(tenantId, sessionId, attemptId, UUID.randomUUID(),
                "PERSONAL_INTRODUCTION", ScoringMethod.UNSCORED, "SPEAKING");
        when(answerRepository.findByAttemptPublicIdAndTenantId(attemptId, tenantId)).thenReturn(List.of(unscorable));

        var input = service.findReportInputsForAttempt(tenantId, attemptId).getFirst();

        assertThat(input.publishable()).isTrue();
        assertThat(input.blockingReason()).isNull();
    }
}
