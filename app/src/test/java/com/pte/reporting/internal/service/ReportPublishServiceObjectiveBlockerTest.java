package com.pte.reporting.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptSummaryView;
import com.pte.reporting.domain.ExamResult;
import com.pte.reporting.internal.exception.ReportPublicationNotReadyException;
import com.pte.reporting.internal.repository.ExamResultRepository;
import com.pte.scoring.RubricTraceService;
import com.pte.scoring.ScoringService;
import com.pte.scoring.dto.response.ReportPublicationScoringView;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import com.pte.session.SessionService;
import com.pte.shared.audit.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-03 / H4 in reporting. Scoring flags an unscored objective answer with {@code OBJECTIVE_NOT_SCORED}; reporting
 * must list it per attempt with the task type and reason (guard tests that pass today), and must NOT count it for an
 * attempt whose report was already published before the change (RED today: the blocker is applied to every attempt).
 * An old fully scored session keeps publishing: see {@code ReportPublishServiceTest.publishSession_persistsSnapshot...}.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportPublishServiceObjectiveBlockerTest {

    @Mock
    private SessionService sessionService;
    @Mock
    private AttemptService attemptService;
    @Mock
    private ScoringService scoringService;
    @Mock
    private ScoreAggregationService aggregationService;
    @Mock
    private ReportSnapshotCodec snapshotCodec;
    @Mock
    private ExamResultRepository examResultRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private RubricTraceService rubricTraceService;
    @Mock
    private AuditLogService auditLogService;

    private ReportPublishService service;
    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ReportPublishService(sessionService, attemptService, scoringService, aggregationService,
                snapshotCodec, examResultRepository, eventPublisher, rubricTraceService, auditLogService, com.pte.TestClocks.fixed());
    }

    private AttemptSummaryView attempt(UUID attemptId) {
        return new AttemptSummaryView(attemptId, sessionId, UUID.randomUUID(), tenantId);
    }

    private ReportScoringAnswerView unscoredObjective(UUID attemptId, UUID answerId) {
        return new ReportScoringAnswerView(answerId, attemptId, UUID.randomUUID(), "MC_READING_SINGLE", "READING",
                "OBJECTIVE", null, null, null, null, null, null, null, null, false, "OBJECTIVE_NOT_SCORED", 0);
    }

    private ExamResult publishedReport(AttemptSummaryView attempt) {
        ExamResult report = new ExamResult();
        report.setAttemptPublicId(attempt.attemptPublicId());
        report.setSessionPublicId(sessionId);
        report.setStudentPublicId(attempt.studentPublicId());
        report.setTenantId(tenantId);
        report.publishSnapshot("{}", UUID.randomUUID(), UUID.randomUUID(), 1, Instant.parse("2026-11-01T00:00:00Z"));
        return report;
    }

    @Test
    void preflightListsTheUnscoredObjectiveAnswerWithAttemptTaskTypeAndReason() {
        UUID attemptId = UUID.randomUUID();
        UUID answerId = UUID.randomUUID();
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId)).thenReturn(List.of(attempt(attemptId)));
        when(sessionService.isSessionClosed(sessionId, tenantId)).thenReturn(true);
        when(scoringService.getReportScoringInputs(tenantId, sessionId))
                .thenReturn(List.of(unscoredObjective(attemptId, answerId)));
        when(examResultRepository.findByAttemptPublicId(attemptId)).thenReturn(Optional.empty());

        var readiness = service.preflight(sessionId, tenantId);

        assertThat(readiness.canPublish()).isFalse();
        assertThat(readiness.blockers()).singleElement().satisfies(blocker -> {
            assertThat(blocker.attemptPublicId()).isEqualTo(attemptId);
            assertThat(blocker.answerPublicId()).isEqualTo(answerId);
            assertThat(blocker.taskType()).isEqualTo("MC_READING_SINGLE");
            assertThat(blocker.section()).isEqualTo("READING");
            assertThat(blocker.reason()).isEqualTo("OBJECTIVE_NOT_SCORED");
        });
    }

    @Test
    void publishIsRejectedForTheWholeCohortWhileAnObjectiveAnswerIsUnscored() {
        UUID attemptId = UUID.randomUUID();
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId)).thenReturn(List.of(attempt(attemptId)));
        when(scoringService.lockForReportPublication(eq(tenantId), eq(sessionId), any())).thenReturn(
                new ReportPublicationScoringView(UUID.randomUUID(), List.of(unscoredObjective(attemptId, UUID.randomUUID()))));
        when(examResultRepository.findByAttemptPublicId(attemptId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publishSession(sessionId, tenantId, UUID.randomUUID()))
                .isInstanceOf(ReportPublicationNotReadyException.class);

        verify(examResultRepository, never()).save(any());
    }

    @Test
    void anAttemptThatWasAlreadyPublishedDoesNotCountTowardTheObjectiveBlocker() {
        AttemptSummaryView published = attempt(UUID.randomUUID());
        AttemptSummaryView pending = attempt(UUID.randomUUID());
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId))
                .thenReturn(List.of(published, pending));
        when(sessionService.isSessionClosed(sessionId, tenantId)).thenReturn(true);
        when(scoringService.getReportScoringInputs(tenantId, sessionId)).thenReturn(List.of(
                unscoredObjective(published.attemptPublicId(), UUID.randomUUID()),
                unscoredObjective(pending.attemptPublicId(), UUID.randomUUID())));
        when(examResultRepository.findByAttemptPublicId(published.attemptPublicId()))
                .thenReturn(Optional.of(publishedReport(published)));
        when(examResultRepository.findByAttemptPublicId(pending.attemptPublicId())).thenReturn(Optional.empty());

        var readiness = service.preflight(sessionId, tenantId);

        assertThat(readiness.blockers()).singleElement()
                .satisfies(blocker -> assertThat(blocker.attemptPublicId()).isEqualTo(pending.attemptPublicId()));
        assertThat(readiness.canPublish()).isFalse();
    }

    @Test
    void aSessionWhoseOnlyUnscoredObjectiveAnswersBelongToPublishedAttemptsCanStillBePublished() {
        AttemptSummaryView published = attempt(UUID.randomUUID());
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId)).thenReturn(List.of(published));
        when(sessionService.isSessionClosed(sessionId, tenantId)).thenReturn(true);
        when(scoringService.getReportScoringInputs(tenantId, sessionId))
                .thenReturn(List.of(unscoredObjective(published.attemptPublicId(), UUID.randomUUID())));
        when(examResultRepository.findByAttemptPublicId(published.attemptPublicId()))
                .thenReturn(Optional.of(publishedReport(published)));

        var readiness = service.preflight(sessionId, tenantId);

        assertThat(readiness.blockers()).isEmpty();
        assertThat(readiness.canPublish()).isTrue();
    }
}
