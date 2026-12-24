package com.pte.scoring.internal.service.examiner.issue;

import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptExaminerPromptView;
import com.pte.attempt.dto.response.AttemptSummaryView;
import com.pte.identity.IdentityService;
import com.pte.identity.dto.response.StudentDisplayNameView;
import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.GradingAssignment;
import com.pte.scoring.domain.GradingIssue;
import com.pte.scoring.dto.response.HostGradingIssueResponse;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.repository.GradingAssignmentRepository;
import com.pte.scoring.internal.repository.GradingIssueRepository;
import com.pte.scoring.internal.service.staff.ScoringEligibilityQueryService;
import com.pte.session.SessionService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The host's list of every grading issue in one session, with the student and question each one is about. */
@Service
public class HostGradingIssueQueryService {

    private final SessionService sessionService;
    private final GradingAssignmentRepository assignmentRepository;
    private final GradingIssueRepository issueRepository;
    private final AiEvaluationRepository answerRepository;
    private final ScoringEligibilityQueryService eligibilityQueryService;
    private final AttemptService attemptService;
    private final IdentityService identityService;

    public HostGradingIssueQueryService(SessionService sessionService,
            GradingAssignmentRepository assignmentRepository, GradingIssueRepository issueRepository,
            AiEvaluationRepository answerRepository, ScoringEligibilityQueryService eligibilityQueryService,
            AttemptService attemptService, IdentityService identityService) {
        this.sessionService = sessionService;
        this.assignmentRepository = assignmentRepository;
        this.issueRepository = issueRepository;
        this.answerRepository = answerRepository;
        this.eligibilityQueryService = eligibilityQueryService;
        this.attemptService = attemptService;
        this.identityService = identityService;
    }

    @Transactional(readOnly = true)
    public List<HostGradingIssueResponse> list(UUID sessionPublicId, CurrentUser caller) {
        UUID tenantId = caller.tenantId();
        sessionService.verifyHostAccess(sessionPublicId, tenantId);

        Map<Long, GradingAssignment> assignments = assignmentRepository
                .findByTenantIdAndSessionPublicIdAndDeletedFalse(tenantId, sessionPublicId).stream()
                .collect(Collectors.toMap(GradingAssignment::getId, Function.identity()));
        if (assignments.isEmpty()) {
            return List.of();
        }
        List<GradingIssue> issues = issueRepository
                .findByTenantIdAndAssignmentIdInAndDeletedFalseOrderByReportedAtAsc(tenantId, assignments.keySet());
        if (issues.isEmpty()) {
            return List.of();
        }

        Set<UUID> attemptIds = issues.stream()
                .map(issue -> assignments.get(issue.getAssignmentId()).getAttemptPublicId())
                .collect(Collectors.toSet());
        Map<UUID, Integer> questionNumbers = questionNumbers(sessionPublicId, tenantId, attemptIds);
        Map<UUID, UUID> studentByAttempt = attemptService.getSubmittedAttemptsForSession(sessionPublicId, tenantId)
                .stream()
                .filter(attempt -> attemptIds.contains(attempt.attemptPublicId()))
                .collect(Collectors.toMap(AttemptSummaryView::attemptPublicId, AttemptSummaryView::studentPublicId,
                        (left, right) -> left));
        Map<UUID, StudentDisplayNameView> students = identityService.getStudentDisplayNames(tenantId,
                Set.copyOf(studentByAttempt.values()));

        return issues.stream().map(issue -> {
            GradingAssignment work = assignments.get(issue.getAssignmentId());
            UUID studentId = studentByAttempt.get(work.getAttemptPublicId());
            StudentDisplayNameView student = studentId == null ? null : students.get(studentId);
            return new HostGradingIssueResponse(issue.getPublicId(), work.getAttemptPublicId(),
                    issue.getAnswerPublicId(), studentId, student == null ? null : student.displayName(),
                    issue.getAnswerPublicId() == null ? null : questionNumbers.get(issue.getAnswerPublicId()),
                    work.getExaminerPublicId(), issue.getType(), issue.getDescription(), issue.getStatus(),
                    issue.getReportedAt(), issue.getResolvedAt(), issue.getResolution());
        }).toList();
    }

    /** Each eligible answer's 1-based position, ordered by prompt as the examiner's attempt screen orders them. */
    private Map<UUID, Integer> questionNumbers(UUID sessionPublicId, UUID tenantId, Set<UUID> attemptIds) {
        Map<UUID, List<AiEvaluation>> answersByAttempt = answerRepository
                .findBySessionPublicIdAndTenantIdAndAttemptPublicIdIn(sessionPublicId, tenantId, List.copyOf(attemptIds))
                .stream()
                .filter(eligibilityQueryService::isAiEligible)
                .collect(Collectors.groupingBy(AiEvaluation::getAttemptPublicId));
        Map<UUID, Integer> numbers = new HashMap<>();
        answersByAttempt.forEach((attemptId, answers) -> {
            List<UUID> itemIds = answers.stream().map(AiEvaluation::getItemPublicId)
                    .filter(Objects::nonNull).distinct().toList();
            Map<UUID, AttemptExaminerPromptView> prompts = attemptService
                    .getExaminerPrompts(attemptId, sessionPublicId, tenantId, itemIds);
            List<AiEvaluation> ordered = answers.stream()
                    .filter(answer -> answer.getItemPublicId() != null && prompts.containsKey(answer.getItemPublicId()))
                    .sorted(Comparator.comparingInt(answer -> prompts.get(answer.getItemPublicId()).orderIndex()))
                    .toList();
            for (int i = 0; i < ordered.size(); i++) {
                numbers.put(ordered.get(i).getAnswerPublicId(), i + 1);
            }
        });
        return numbers;
    }
}
