package com.pte.reporting;

import com.pte.reporting.internal.repository.ExamResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only reporting counts for dashboards. Tenant-scoped and soft-delete
 * filtered; uses only this module's own repository.
 */
@Service
public class ReportingOverviewService {

    private final ExamResultRepository reportRepository;

    public ReportingOverviewService(ExamResultRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    /** Unpublished reports per exam; exams with none are absent. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> awaitingPublicationBySession(UUID tenantId) {
        Map<UUID, Long> bySession = new HashMap<>();
        for (Object[] row : reportRepository.countUnpublishedByTenantGroupedBySession(tenantId)) {
            bySession.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return bySession;
    }

    /** The tenant's exams with at least one report not yet published, the unit the host publishes by. */
    @Transactional(readOnly = true)
    public long countSessionsAwaitingPublication(UUID tenantId) {
        return reportRepository.countSessionsWithUnpublishedByTenant(tenantId);
    }

    /** Attempt reports of the tenant that have been created but not yet published to the student. */
    @Transactional(readOnly = true)
    public long countAwaitingPublication(UUID tenantId) {
        return reportRepository.countByTenantIdAndPublishedFalseAndDeletedFalse(tenantId);
    }
}
