package com.pte.scoring;

import com.pte.scoring.domain.enums.ScoringAnswerStatus;
import com.pte.scoring.internal.service.grading.SessionGradingGateway;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only grading backlog for dashboards. Grouped counts only (a tenant can hold
 * a very large number of answer rows), every query tenant-scoped and soft-delete
 * filtered, and only this module's own repositories and the session grading gateway are used.
 */
@Service
public class ScoringOverviewService {

    private final AiEvaluationRepository answerRepository;
    private final SessionGradingGateway gateway;

    public ScoringOverviewService(AiEvaluationRepository answerRepository,
            SessionGradingGateway gateway) {
        this.answerRepository = answerRepository;
        this.gateway = gateway;
    }

    /**
     * Answer counts by scoring state plus the number of closed sessions whose grading cohort is
     * frozen but not yet completed (grading started, finalisation still outstanding). Public and
     * plain so it can be cached as JSON.
     */
    public record ScoringBacklog(long pendingAnswers, long aiScoringAnswers, long failedAnswers,
            long closedSessionsAwaitingFinalisation) {
    }

    /** One exam's answers still waiting for a score ({@code PENDING} or {@code AI_SCORING}) and those that failed. */
    public record SessionBacklog(long scoringAnswers, long failedAnswers) {
    }

    /** The same backlog split by exam; exams whose every answer is scored are absent. */
    @Transactional(readOnly = true)
    public Map<UUID, SessionBacklog> backlogBySession(UUID tenantId) {
        Map<UUID, long[]> counts = new HashMap<>();
        for (Object[] row : answerRepository.countUnfinishedByTenantGroupedBySession(tenantId)) {
            long[] pair = counts.computeIfAbsent((UUID) row[0], ignored -> new long[2]);
            int slot = row[1] == ScoringAnswerStatus.SCORING_FAILED ? 1 : 0;
            pair[slot] += ((Number) row[2]).longValue();
        }
        Map<UUID, SessionBacklog> bySession = new HashMap<>();
        counts.forEach((session, pair) -> bySession.put(session, new SessionBacklog(pair[0], pair[1])));
        return bySession;
    }

    @Transactional(readOnly = true)
    public ScoringBacklog backlog(UUID tenantId) {
        Map<ScoringAnswerStatus, Long> byStatus = new EnumMap<>(ScoringAnswerStatus.class);
        for (Object[] row : answerRepository.countByTenantGroupedByStatus(tenantId)) {
            byStatus.put((ScoringAnswerStatus) row[0], ((Number) row[1]).longValue());
        }
        return new ScoringBacklog(
                byStatus.getOrDefault(ScoringAnswerStatus.PENDING, 0L),
                byStatus.getOrDefault(ScoringAnswerStatus.AI_SCORING, 0L),
                byStatus.getOrDefault(ScoringAnswerStatus.SCORING_FAILED, 0L),
                gateway.countFrozen(tenantId));
    }
}
