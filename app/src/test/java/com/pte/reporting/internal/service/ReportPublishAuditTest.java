package com.pte.reporting.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptScoreContextView;
import com.pte.attempt.dto.response.AttemptSummaryView;
import com.pte.reporting.domain.ExamResult;
import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.reporting.internal.exception.ReportPublicationNotReadyException;
import com.pte.reporting.internal.repository.ExamResultRepository;
import com.pte.scoring.RubricTraceService;
import com.pte.scoring.ScoringService;
import com.pte.scoring.dto.response.ItemScoreTraceView;
import com.pte.scoring.dto.response.ItemTraceKind;
import com.pte.scoring.dto.response.ReportPublicationScoringView;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import com.pte.session.SessionService;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-09 / NFR-06 (phase 07): publishing the results of a session writes exactly one audit row, in the publishing
 * transaction (so a rolled-back publication leaves none). The row names the Host who published and the cohort size;
 * it never carries scores or the snapshot.
 *
 * <p>Expected new symbols: {@code ReportPublishService} constructor
 * {@code (SessionService, AttemptService, ScoringService, ScoreAggregationService, ReportSnapshotCodec,
 * ExamResultRepository, ApplicationEventPublisher, RubricTraceService, AuditLogService, Clock)}; constants
 * {@code ReportingConstants.AUDIT_AGGREGATE_RESULT_PUBLICATION}, {@code AUDIT_ACTION_RESULTS_PUBLISHED} and the summary
 * format {@code RESULTS_PUBLISHED_SUMMARY} ("%d" = cohort size). Audit: five-argument
 * {@code AuditLogService.record(caller, AUDIT_AGGREGATE_RESULT_PUBLICATION, sessionPublicId, action, summary)} where the
 * caller carries the publishing actor's public id and the session tenant. A replay that finds every attempt already
 * published, and a session with no submitted attempt, write no row. {@code ReportPublishServiceTest} and
 * {@code ReportPublishServiceObjectiveBlockerTest} need the new constructor argument.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportPublishAuditTest {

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
    private final UUID actorId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final UUID answerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ReportPublishService(sessionService, attemptService, scoringService, aggregationService,
                snapshotCodec, examResultRepository, eventPublisher, rubricTraceService, auditLogService,
                com.pte.TestClocks.fixed());
    }

    private AttemptSummaryView attempt() {
        AttemptSummaryView attempt = new AttemptSummaryView(attemptId, sessionId, UUID.randomUUID(), tenantId,
                UUID.randomUUID());
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId)).thenReturn(List.of(attempt));
        return attempt;
    }

    private ExamResult report(AttemptSummaryView attempt, boolean published) {
        ExamResult report = new ExamResult();
        report.setAttemptPublicId(attempt.attemptPublicId());
        report.setSessionPublicId(attempt.sessionPublicId());
        report.setStudentPublicId(attempt.studentPublicId());
        report.setTenantId(attempt.tenantId());
        report.setSnapshotPublicId(attempt.snapshotPublicId());
        report.setPublished(published);
        when(examResultRepository.findByAttemptPublicId(attemptId)).thenReturn(Optional.of(report));
        return report;
    }

    private ReportScoringAnswerView input(boolean publishable, String blocker) {
        return new ReportScoringAnswerView(answerId, attemptId, UUID.randomUUID(), "READ_ALOUD", "SPEAKING",
                "AI_SPEECH", 84, "REAL", "provider", "model", "v1", null, "AI", publishable ? 84 : null,
                publishable, blocker, 0);
    }

    private void stubReadyCohort(ReportScoringAnswerView input) {
        when(scoringService.lockForReportPublication(eq(tenantId), eq(sessionId), any()))
                .thenReturn(new ReportPublicationScoringView(UUID.randomUUID(), List.of(input)));
        Map<Skill, SkillScore> skills = new EnumMap<>(Skill.class);
        skills.put(Skill.SPEAKING, SkillScore.of(74));
        ReportScoreAggregation aggregation = new ReportScoreAggregation(
                new AttemptScoreContextView(UUID.randomUUID(), 7, Set.of("SPEAKING")),
                new AttemptScoreSummary(SkillScore.of(74), skills));
        when(aggregationService.aggregateBatchFromInputs(any(), any())).thenReturn(Map.of(attemptId, aggregation));
        when(rubricTraceService.traceItems(any())).thenReturn(Map.of(answerId,
                new ItemScoreTraceView(answerId, ItemTraceKind.LEGACY_NO_TRACE, null, null)));
        when(snapshotCodec.encode(any(), any(), any(), any())).thenReturn("immutable-snapshot");
    }

    private void verifyNoAuditRow() {
        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void publishingWritesOneAuditRowForTheHostWithTheCohortSize() {
        AttemptSummaryView attempt = attempt();
        report(attempt, false);
        stubReadyCohort(input(true, null));

        int published = service.publishSession(sessionId, tenantId, actorId);

        assertThat(published).isOne();
        ArgumentCaptor<CurrentUser> caller = ArgumentCaptor.forClass(CurrentUser.class);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService, times(1)).record(caller.capture(),
                eq(ReportingConstants.AUDIT_AGGREGATE_RESULT_PUBLICATION), eq(sessionId.toString()),
                eq(ReportingConstants.AUDIT_ACTION_RESULTS_PUBLISHED), summary.capture());
        assertThat(caller.getValue().userId()).isEqualTo(actorId);
        assertThat(caller.getValue().tenantId()).isEqualTo(tenantId);
        assertThat(summary.getValue()).isEqualTo(ReportingConstants.RESULTS_PUBLISHED_SUMMARY.formatted(1))
                .doesNotContain("immutable-snapshot").doesNotContain("74");
    }

    @Test
    void aBlockedCohortRollsBackAndWritesNoAuditRow() {
        attempt();
        when(scoringService.lockForReportPublication(eq(tenantId), eq(sessionId), any())).thenReturn(
                new ReportPublicationScoringView(UUID.randomUUID(), List.of(input(false, "NO_SELECTED_SOURCE"))));

        assertThatThrownBy(() -> service.publishSession(sessionId, tenantId, actorId))
                .isInstanceOf(ReportPublicationNotReadyException.class);

        verifyNoAuditRow();
    }

    @Test
    void aReplayThatFindsEveryAttemptAlreadyPublishedWritesNoSecondRow() {
        AttemptSummaryView attempt = attempt();
        ExamResult already = report(attempt, true);
        already.publishSnapshot("old-snapshot", UUID.randomUUID(), actorId, 1,
                java.time.Instant.parse("2026-11-27T00:00:00Z"));
        stubReadyCohort(input(true, null));

        service.publishSession(sessionId, tenantId, actorId);

        verify(eventPublisher, never()).publishEvent(any());
        verifyNoAuditRow();
    }

    @Test
    void aSessionWithNoSubmittedAttemptPublishesNothingAndWritesNoAuditRow() {
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId)).thenReturn(List.of());

        int published = service.publishSession(sessionId, tenantId, actorId);

        assertThat(published).isZero();
        verifyNoAuditRow();
    }
}
