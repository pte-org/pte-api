package com.pte.overview.internal.service;

import com.pte.overview.internal.dto.response.grading.ExamGradingStage;
import com.pte.overview.internal.dto.response.grading.ExamGradingStatusResponse;
import com.pte.reporting.ReportingOverviewService;
import com.pte.scoring.ScoringOverviewService;
import com.pte.scoring.ScoringOverviewService.SessionBacklog;
import com.pte.session.SessionService;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The grading stage of each of the host's exams that still has work, so the exam list can filter by it and the
 * dashboard's to-do items can open exactly those exams. Built from grouped counts only, one query per module.
 */
@Service
public class HostExamGradingService {

    private static final SessionBacklog NO_BACKLOG = new SessionBacklog(0, 0);

    private final ScoringOverviewService scoring;
    private final ReportingOverviewService reporting;
    private final SessionService sessions;

    public HostExamGradingService(ScoringOverviewService scoring, ReportingOverviewService reporting,
            SessionService sessions) {
        this.scoring = scoring;
        this.reporting = reporting;
        this.sessions = sessions;
    }

    public List<ExamGradingStatusResponse> statuses(UUID tenantId) {
        Map<UUID, SessionBacklog> backlog = scoring.backlogBySession(tenantId);
        Set<UUID> frozen = new HashSet<>(sessions.frozenGradingSessionIds(tenantId));
        Map<UUID, Long> unpublished = reporting.awaitingPublicationBySession(tenantId);

        Set<UUID> exams = new HashSet<>(backlog.keySet());
        exams.addAll(frozen);
        exams.addAll(unpublished.keySet());
        return exams.stream()
                .map(exam -> status(exam, backlog.getOrDefault(exam, NO_BACKLOG), frozen.contains(exam),
                        unpublished.getOrDefault(exam, 0L)))
                .filter(status -> status.stage() != null)
                .toList();
    }

    private static ExamGradingStatusResponse status(UUID exam, SessionBacklog backlog, boolean frozen,
            long unpublished) {
        return new ExamGradingStatusResponse(exam, stageOf(backlog, frozen, unpublished), backlog.failedAnswers(),
                backlog.scoringAnswers(), frozen, unpublished);
    }

    private static ExamGradingStage stageOf(SessionBacklog backlog, boolean frozen, long unpublished) {
        if (backlog.failedAnswers() > 0) {
            return ExamGradingStage.FAILED;
        }
        if (backlog.scoringAnswers() > 0) {
            return ExamGradingStage.SCORING;
        }
        if (frozen) {
            return ExamGradingStage.AWAITING_FINALISATION;
        }
        return unpublished > 0 ? ExamGradingStage.AWAITING_PUBLICATION : null;
    }
}
