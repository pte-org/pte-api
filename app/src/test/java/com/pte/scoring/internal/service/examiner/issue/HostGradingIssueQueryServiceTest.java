package com.pte.scoring.internal.service.examiner.issue;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptExaminerPromptView;
import com.pte.attempt.dto.response.AttemptSummaryView;
import com.pte.identity.IdentityService;
import com.pte.identity.dto.response.StudentDisplayNameView;
import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.GradingAssignment;
import com.pte.scoring.domain.GradingIssue;
import com.pte.scoring.domain.enums.ExaminerGradingIssueStatus;
import com.pte.scoring.domain.enums.ExaminerGradingIssueType;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.dto.response.HostGradingIssueResponse;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.repository.GradingAssignmentRepository;
import com.pte.scoring.internal.repository.GradingIssueRepository;
import com.pte.scoring.internal.service.staff.ScoringEligibilityQueryService;
import com.pte.scoring.support.EvaluationFixtures;
import com.pte.session.SessionService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The host's per-session list of grading issues: who, which question, and the session access check. */
@ExtendWith(MockitoExtension.class)
class HostGradingIssueQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T09:00:00Z");

    @Mock
    private SessionService sessionService;
    @Mock
    private GradingAssignmentRepository assignmentRepository;
    @Mock
    private GradingIssueRepository issueRepository;
    @Mock
    private AiEvaluationRepository answerRepository;
    @Mock
    private ScoringEligibilityQueryService eligibilityQueryService;
    @Mock
    private AttemptService attemptService;
    @Mock
    private IdentityService identityService;

    private HostGradingIssueQueryService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID examinerId = UUID.randomUUID();
    private final CurrentUser host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    private GradingAssignment assignment;

    @BeforeEach
    void setUp() {
        service = new HostGradingIssueQueryService(sessionService, assignmentRepository, issueRepository,
                answerRepository, eligibilityQueryService, attemptService, identityService);
        assignment = new GradingAssignment(tenantId, sessionId, attemptId, examinerId, 3, UUID.randomUUID(), NOW);
        assignment.setPublicId(UUID.randomUUID());
        assignment.setId(7L);
    }

    @Test
    void numbersTheQuestionByPromptOrderAndNamesTheStudent() {
        // Stored out of order: the examiner sees them by prompt order, so the third prompt is question 3.
        AiEvaluation third = answer();
        AiEvaluation first = answer();
        AiEvaluation second = answer();
        when(assignmentRepository.findByTenantIdAndSessionPublicIdAndDeletedFalse(tenantId, sessionId))
                .thenReturn(List.of(assignment));
        GradingIssue open = issue(third.getAnswerPublicId());
        GradingIssue withdrawn = issue(first.getAnswerPublicId());
        withdrawn.withdraw(examinerId, NOW.plusSeconds(60));
        when(issueRepository.findByTenantIdAndAssignmentIdInAndDeletedFalseOrderByReportedAtAsc(tenantId, Set.of(7L)))
                .thenReturn(List.of(open, withdrawn));
        when(answerRepository.findBySessionPublicIdAndTenantIdAndAttemptPublicIdIn(sessionId, tenantId, List.of(attemptId)))
                .thenReturn(List.of(third, first, second));
        when(eligibilityQueryService.isAiEligible(any())).thenReturn(true);
        when(attemptService.getExaminerPrompts(eq(attemptId), eq(sessionId), eq(tenantId), anyCollection()))
                .thenReturn(Map.of(
                        first.getItemPublicId(), prompt(first, 10),
                        second.getItemPublicId(), prompt(second, 20),
                        third.getItemPublicId(), prompt(third, 30)));
        when(attemptService.getSubmittedAttemptsForSession(sessionId, tenantId))
                .thenReturn(List.of(new AttemptSummaryView(attemptId, sessionId, studentId, tenantId)));
        when(identityService.getStudentDisplayNames(tenantId, Set.of(studentId)))
                .thenReturn(Map.of(studentId, new StudentDisplayNameView(studentId, "Nguyen A", "a@example.com")));

        List<HostGradingIssueResponse> rows = service.list(sessionId, host);

        assertThat(rows).hasSize(2);
        HostGradingIssueResponse row = rows.get(0);
        assertThat(row.issuePublicId()).isEqualTo(open.getPublicId());
        assertThat(row.questionNumber()).isEqualTo(3);
        assertThat(row.studentName()).isEqualTo("Nguyen A");
        assertThat(row.examinerPublicId()).isEqualTo(examinerId);
        assertThat(row.attemptPublicId()).isEqualTo(attemptId);
        assertThat(row.status()).isEqualTo(ExaminerGradingIssueStatus.OPEN);
        assertThat(rows.get(1).questionNumber()).isEqualTo(1);
        assertThat(rows.get(1).status()).isEqualTo(ExaminerGradingIssueStatus.WITHDRAWN);
        verify(sessionService).verifyHostAccess(sessionId, tenantId);
    }

    @Test
    void aSessionOfAnotherTenantIsRefusedBeforeReadingIssues() {
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND))
                .when(sessionService).verifyHostAccess(sessionId, tenantId);

        assertThatThrownBy(() -> service.list(sessionId, host)).isInstanceOf(ResponseStatusException.class);
        verify(issueRepository, never()).findByTenantIdAndAssignmentIdInAndDeletedFalseOrderByReportedAtAsc(any(), any());
    }

    @Test
    void aSessionWithoutAssignmentsHasNoIssues() {
        when(assignmentRepository.findByTenantIdAndSessionPublicIdAndDeletedFalse(tenantId, sessionId))
                .thenReturn(List.of());

        assertThat(service.list(sessionId, host)).isEmpty();
        verify(issueRepository, never()).findByTenantIdAndAssignmentIdInAndDeletedFalseOrderByReportedAtAsc(any(), any());
    }

    private AiEvaluation answer() {
        return EvaluationFixtures.ai(tenantId, sessionId, attemptId, UUID.randomUUID(), "READ_ALOUD",
                ScoringMethod.AI_SPEECH);
    }

    private AttemptExaminerPromptView prompt(AiEvaluation answer, int orderIndex) {
        return new AttemptExaminerPromptView(answer.getItemPublicId(), orderIndex, "SPEAKING", "READ_ALOUD", "t",
                "p", null, null, null, null, List.of(), null);
    }

    private GradingIssue issue(UUID answerId) {
        GradingIssue issue = new GradingIssue(tenantId, 7L, answerId, ExaminerGradingIssueType.AUDIO_UNAVAILABLE,
                "No sound", examinerId, NOW);
        issue.setPublicId(UUID.randomUUID());
        return issue;
    }
}
