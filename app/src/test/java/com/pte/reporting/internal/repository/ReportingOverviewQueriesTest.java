package com.pte.reporting.internal.repository;

import com.pte.reporting.ReportingOverviewService;
import com.pte.reporting.domain.ExamResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Unpublished-report count behind {@link ReportingOverviewService}: published flag, soft delete, tenant isolation. */
@DataJpaTest
@Import(ReportingOverviewService.class)
class ReportingOverviewQueriesTest {

    @Autowired
    private ReportingOverviewService service;

    @Autowired
    private ExamResultRepository reports;

    private void report(UUID tenant, boolean published, boolean deleted) {
        report(tenant, UUID.randomUUID(), published, deleted);
    }

    private void report(UUID tenant, UUID session, boolean published, boolean deleted) {
        ExamResult report = new ExamResult();
        report.setTenantId(tenant);
        report.setStudentPublicId(UUID.randomUUID());
        report.setAttemptPublicId(UUID.randomUUID());
        report.setSessionPublicId(session);
        report.setPublished(published);
        report.setPublishedAt(published ? Instant.parse("2026-10-01T00:00:00Z") : null);
        report.setDeleted(deleted);
        reports.saveAndFlush(report);
    }

    @Test
    void countsTheExamsThatStillHaveAnUnpublishedReport() {
        UUID tenant = UUID.randomUUID();
        UUID twoWaiting = UUID.randomUUID();
        UUID oneWaiting = UUID.randomUUID();
        UUID allPublished = UUID.randomUUID();
        report(tenant, twoWaiting, false, false);
        report(tenant, twoWaiting, false, false);
        report(tenant, oneWaiting, false, false);
        report(tenant, oneWaiting, true, false);
        report(tenant, allPublished, true, false);
        report(tenant, UUID.randomUUID(), false, true);
        report(UUID.randomUUID(), UUID.randomUUID(), false, false);

        assertThat(service.countAwaitingPublication(tenant)).isEqualTo(3);
        assertThat(service.countSessionsAwaitingPublication(tenant)).isEqualTo(2);
    }

    @Test
    void countsOnlyUnpublishedReports() {
        UUID tenant = UUID.randomUUID();
        report(tenant, false, false);
        report(tenant, false, false);
        report(tenant, true, false);
        report(tenant, true, false);
        report(tenant, true, false);

        assertThat(service.countAwaitingPublication(tenant)).isEqualTo(2);
    }

    @Test
    void softDeletedReportsAreNotCounted() {
        UUID tenant = UUID.randomUUID();
        report(tenant, false, false);
        report(tenant, false, true);
        report(tenant, false, true);

        assertThat(service.countAwaitingPublication(tenant)).isEqualTo(1);
    }

    @Test
    void anotherTenantsReportsNeverLeakIntoTheCount() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        report(tenantA, false, false);
        for (int i = 0; i < 6; i++) {
            report(tenantB, false, false);
        }

        assertThat(service.countAwaitingPublication(tenantA)).isEqualTo(1);
        assertThat(service.countAwaitingPublication(tenantB)).isEqualTo(6);
    }

    @Test
    void aTenantWithNoReportsHasNothingAwaitingPublication() {
        report(UUID.randomUUID(), false, false);

        assertThat(service.countAwaitingPublication(UUID.randomUUID())).isZero();
    }

    @Test
    void aTenantWhoseReportsAreAllPublishedHasNothingAwaitingPublication() {
        UUID tenant = UUID.randomUUID();
        report(tenant, true, false);
        report(tenant, true, false);

        assertThat(service.countAwaitingPublication(tenant)).isZero();
    }
}
