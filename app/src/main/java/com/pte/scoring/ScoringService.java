package com.pte.scoring;

import com.pte.scoring.dto.response.AiEligibleAttemptView;
import com.pte.scoring.dto.response.HostScoreReviewResponse;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import com.pte.scoring.dto.response.ReportPublicationScoringView;
import com.pte.scoring.dto.request.FinalizeGradingCohortRequest;
import com.pte.scoring.dto.response.GradingCohortPreviewResponse;
import com.pte.scoring.dto.response.GradingCohortResponse;
import com.pte.scoring.internal.service.examiner.ExaminerWorkQueryService;
import com.pte.scoring.internal.service.selection.ScorePublicationLockService;
import com.pte.scoring.internal.service.grading.GradingCohortService;
import com.pte.scoring.internal.service.staff.ScoringEligibilityQueryService;
import com.pte.scoring.internal.service.review.ScoringReviewReadQueryService;
import com.pte.scoring.internal.service.ai.PracticeAiScoringService;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The only door other modules use to reach {@code scoring}. Every internal
 * service, repository, and controller stays in {@code internal/}.
 *
 * <p>Starts with the one method known to have a cross-module caller: {@code
 * reporting} (Phase 10) aggregating an attempt's scored answers into its
 * skill report. No caller existed in Phase 08 itself, so this facade wasn't
 * created until now — same YAGNI-scoped pattern as every other module's
 * public facade.
 */
@Service
public class ScoringService {

    private final ScoringEligibilityQueryService scoringEligibilityQueryService;
    private final ExaminerWorkQueryService examinerWorkQueryService;
    private final ScoringReviewReadQueryService scoringReviewReadQueryService;
    private final ScorePublicationLockService scorePublicationLockService;
    private final GradingCohortService gradingCohortService;
    private final PracticeAiScoringService practiceAiScoringService;

    @Autowired
    public ScoringService(ScoringEligibilityQueryService scoringEligibilityQueryService,
            ExaminerWorkQueryService examinerWorkQueryService,
            ScoringReviewReadQueryService scoringReviewReadQueryService,
            ScorePublicationLockService scorePublicationLockService,
            GradingCohortService gradingCohortService,
            PracticeAiScoringService practiceAiScoringService) {
        this.scoringEligibilityQueryService = scoringEligibilityQueryService;
        this.examinerWorkQueryService = examinerWorkQueryService;
        this.scoringReviewReadQueryService = scoringReviewReadQueryService;
        this.scorePublicationLockService = scorePublicationLockService;
        this.gradingCohortService = gradingCohortService;
        this.practiceAiScoringService = practiceAiScoringService;
    }

    /**
     * Scores one practice answer on the exam's 0-100 scale through the same scorers
     * the exam uses. Creates no exam attempt and writes no scoring rows.
     *
     * @throws PracticeScoringException with a public reason when it cannot be scored
     */
    public PracticeAiEvaluation scorePracticeAnswer(PracticeScoringRequest request) {
        if (practiceAiScoringService == null) {
            throw new PracticeScoringException(PracticeScoringFailure.INTERNAL);
        }
        return practiceAiScoringService.score(request);
    }

    /**
     * The scoring rubric version in force now, which a practice session pins when it starts so its answers keep that
     * rubric however late they are scored. Null when practice AI scoring is not wired.
     */
    public UUID activeRubricVersionPublicId() {
        return practiceAiScoringService == null ? null : practiceAiScoringService.activeRubricVersionPublicId();
    }

    /** How the exam would score this task type; unknown codes are {@link PracticeScoringRoute#UNSUPPORTED}. */
    public PracticeScoringRoute practiceScoringRoute(String taskType) {
        if (practiceAiScoringService == null) {
            return PracticeScoringRoute.UNSUPPORTED;
        }
        return practiceAiScoringService.routeFor(taskType);
    }

    /** Candidate attempt counts are derived from each answer's pinned template; null filter means the whole session. */
    public List<AiEligibleAttemptView> findAiEligibleAttempts(UUID sessionPublicId, UUID tenantId,
            List<UUID> attemptPublicIds) {
        return scoringEligibilityQueryService.findEligibleAttempts(sessionPublicId, tenantId, attemptPublicIds);
    }

    /** Returns examiner assignment recipients for a cancellation notification. */
    public List<UUID> findAssignedExaminerPublicIds(UUID tenantId, UUID sessionPublicId) {
        return examinerWorkQueryService.findAssignedExaminerPublicIds(tenantId, sessionPublicId);
    }

    public HostScoreReviewResponse getHostScoreReview(UUID tenantId, UUID sessionPublicId) {
        return scoringReviewReadQueryService.findHostReview(tenantId, sessionPublicId);
    }

    /** Reporting-only read model; Host teacherScore is deliberately excluded. */
    public List<ReportScoringAnswerView> getReportScoringInputs(UUID tenantId, UUID sessionPublicId) {
        return scoringReviewReadQueryService.findReportInputs(tenantId, sessionPublicId);
    }

    public List<ReportScoringAnswerView> getReportScoringInputsForAttempt(UUID tenantId, UUID attemptPublicId) {
        return scoringReviewReadQueryService.findReportInputsForAttempt(tenantId, attemptPublicId);
    }

    /** Holds scoring row locks and installs the publication barrier until the caller transaction commits. */
    public ReportPublicationScoringView lockForReportPublication(UUID tenantId, UUID sessionPublicId,
            UUID proposedPublicationPublicId) {
        return scorePublicationLockService.lockForPublication(tenantId, sessionPublicId,
                proposedPublicationPublicId);
    }

    public GradingCohortPreviewResponse previewGradingCohort(UUID sessionPublicId, UUID tenantId) {
        return gradingCohortService.preview(sessionPublicId, tenantId);
    }

    public GradingCohortResponse finalizeGradingCohort(UUID sessionPublicId, UUID tenantId, UUID actorPublicId,
            FinalizeGradingCohortRequest request) {
        return gradingCohortService.finalizeCohort(sessionPublicId, tenantId, actorPublicId, request);
    }

    public java.util.Optional<com.pte.scoring.dto.response.SessionCohortPublicationView> getCohortPublicationView(
            UUID sessionPublicId, UUID tenantId) {
        return gradingCohortService != null
                ? gradingCohortService.getCohortPublicationView(sessionPublicId, tenantId)
                : java.util.Optional.empty();
    }

    public java.util.Optional<List<String>> evaluateManualPublicationBlockers(
            UUID sessionPublicId, UUID tenantId) {
        return gradingCohortService != null
                ? gradingCohortService.evaluateManualPublicationBlockers(sessionPublicId, tenantId)
                : java.util.Optional.empty();
    }
}
