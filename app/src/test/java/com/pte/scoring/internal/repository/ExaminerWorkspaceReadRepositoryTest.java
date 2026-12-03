package com.pte.scoring.internal.repository;

import com.pte.scoring.domain.GradingAssignment;
import com.pte.scoring.dto.response.ExaminerQueueItemResponse;
import com.pte.scoring.dto.response.ExaminerSessionQueueItemResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "logging.level.root=ERROR",
        "logging.level.org.hibernate.SQL=OFF",
        "spring.jpa.show-sql=false"
})
@Import(ExaminerWorkspaceReadRepository.class)
class ExaminerWorkspaceReadRepositoryTest {

    @Autowired
    private ExaminerWorkspaceReadRepository readRepository;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @ParameterizedTest
    @ValueSource(strings = {"ALL", "PENDING", "IN_PROGRESS", "COMPLETED"})
    void testFindQueueEmptyReturnsZeroForEveryStatus(String status) {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();

        Page<ExaminerQueueItemResponse> resultAsc = readRepository.findQueue(
                tenantId, examinerId, null, status, null, "ASSIGNED_ASC", PageRequest.of(0, 20));

        assertThat(resultAsc.getTotalElements()).isZero();
        assertThat(resultAsc.getContent()).isEmpty();

        Page<ExaminerQueueItemResponse> resultDesc = readRepository.findQueue(
                tenantId, examinerId, null, status, null, "ASSIGNED_DESC", PageRequest.of(0, 20));

        assertThat(resultDesc.getTotalElements()).isZero();
        assertThat(resultDesc.getContent()).isEmpty();
    }

    @Test
    void queueItemsCarryTheirPositionAmongTheExaminersAssignmentsInTheSession() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        UUID otherExaminerId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Instant base = Instant.parse("2026-10-01T00:00:00Z");
        UUID first = assign(tenantId, sessionId, examinerId, base);
        UUID second = assign(tenantId, sessionId, examinerId, base.plusSeconds(60));
        UUID third = assign(tenantId, sessionId, examinerId, base.plusSeconds(120));
        assign(tenantId, sessionId, otherExaminerId, base.plusSeconds(30));
        assign(tenantId, UUID.randomUUID(), examinerId, base.minusSeconds(600));
        entityManager.flush();

        Page<ExaminerQueueItemResponse> result = readRepository.findQueue(
                tenantId, examinerId, sessionId, "ALL", null, "ASSIGNED_ASC", PageRequest.of(0, 20));

        assertThat(result.getContent()).extracting(ExaminerQueueItemResponse::attemptPublicId)
                .containsExactly(first, second, third);
        assertThat(result.getContent()).extracting(ExaminerQueueItemResponse::attemptOrdinal)
                .containsExactly(1, 2, 3);
        assertThat(result.getContent()).extracting(ExaminerQueueItemResponse::savedAnswerCount)
                .containsExactly(0L, 0L, 0L);
    }

    @Test
    void sessionQueueGroupsTheExaminersAssignmentsByExamSession() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        UUID newer = UUID.randomUUID();
        Instant base = Instant.parse("2026-10-01T00:00:00Z");
        assign(tenantId, older, examinerId, base);
        assign(tenantId, older, examinerId, base.plusSeconds(60));
        assign(tenantId, newer, examinerId, base.plusSeconds(120));
        assign(tenantId, older, UUID.randomUUID(), base.plusSeconds(30));
        entityManager.flush();

        Page<ExaminerSessionQueueItemResponse> result = readRepository.findSessionQueue(
                tenantId, examinerId, "ALL", null, "ASSIGNED_ASC", null, null, PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent()).extracting(ExaminerSessionQueueItemResponse::sessionPublicId)
                .containsExactly(older, newer);
        assertThat(result.getContent()).extracting(ExaminerSessionQueueItemResponse::attemptCount)
                .containsExactly(2L, 1L);
        assertThat(result.getContent()).extracting(ExaminerSessionQueueItemResponse::pendingAttemptCount)
                .containsExactly(2L, 1L);
        assertThat(result.getContent()).extracting(ExaminerSessionQueueItemResponse::assignedAt)
                .containsExactly(base, base.plusSeconds(120));
    }

    @Test
    void sessionQueuePagesSessionsAndPutsTheNewestFirstByDefault() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        UUID newer = UUID.randomUUID();
        Instant base = Instant.parse("2026-10-01T00:00:00Z");
        assign(tenantId, older, examinerId, base);
        assign(tenantId, older, examinerId, base.plusSeconds(60));
        assign(tenantId, newer, examinerId, base.plusSeconds(120));
        entityManager.flush();

        Page<ExaminerSessionQueueItemResponse> second = readRepository.findSessionQueue(
                tenantId, examinerId, "PENDING", null, null, null, null, PageRequest.of(1, 1));

        assertThat(second.getTotalElements()).isEqualTo(2);
        assertThat(second.getContent()).extracting(ExaminerSessionQueueItemResponse::sessionPublicId)
                .containsExactly(older);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "COMPLETED"})
    void sessionQueueDropsSessionsWithoutAnAssignmentInTheStatus(String status) {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        assign(tenantId, UUID.randomUUID(), examinerId, Instant.parse("2026-10-01T00:00:00Z"));
        entityManager.flush();

        Page<ExaminerSessionQueueItemResponse> result = readRepository.findSessionQueue(
                tenantId, examinerId, status, "no-such-session", null, null, null, PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getContent()).isEmpty();
    }

    private UUID assign(UUID tenantId, UUID sessionId, UUID examinerId, Instant assignedAt) {
        UUID attemptId = UUID.randomUUID();
        entityManager.persist(new GradingAssignment(tenantId, sessionId, attemptId,
                examinerId, 1, UUID.randomUUID(), assignedAt));
        return attemptId;
    }

    @Test
    void testFindQueueWithSearchAndSession() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        Page<ExaminerQueueItemResponse> result = readRepository.findQueue(
                tenantId, examinerId, sessionId, "IN_PROGRESS", "some-search", "ASSIGNED_ASC", PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getContent()).isEmpty();
    }

    @Test
    void queueDateRangeFiltersAssignmentTimeInclusivelyAtTheDateEnd() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Instant start = Instant.parse("2026-10-10T00:00:00Z");
        UUID included = assign(tenantId, sessionId, examinerId, start.plusSeconds(60));
        UUID includedAtEnd = assign(tenantId, sessionId, examinerId, start.plusSeconds(86_399));
        assign(tenantId, sessionId, examinerId, start.minusSeconds(60));
        assign(tenantId, sessionId, examinerId, start.plusSeconds(86_460));
        entityManager.flush();

        Page<ExaminerQueueItemResponse> result = readRepository.findQueue(
                tenantId, examinerId, sessionId, "ALL", null, "ASSIGNED_ASC",
                start, start.plusSeconds(86_400), PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent()).extracting(ExaminerQueueItemResponse::attemptPublicId)
                .containsExactly(included, includedAtEnd);
    }

    @Test
    void testGetReportsWhenEmptyReturnsZeroSummaryAndEmptyLists() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();

        com.pte.scoring.dto.response.ExaminerReportsResponse reports = readRepository.getReports(
                tenantId, examinerId, null, null, null, null, null);

        assertThat(reports).isNotNull();
        assertThat(reports.summary()).isNotNull();
        assertThat(reports.summary().finalizedCount()).isZero();
        assertThat(reports.summary().inProgressCount()).isZero();
        assertThat(reports.summary().pendingCount()).isZero();
        assertThat(reports.summary().totalAssignedCount()).isZero();
        assertThat(reports.summary().avgGradingDurationMinutes()).isZero();
        assertThat(reports.summary().regradeCount()).isZero();
        assertThat(reports.taskTypeBreakdowns()).isEmpty();
        assertThat(reports.recentFinalizedItems()).isEmpty();
    }

    @Test
    void testGetReportsWithFilters() {
        UUID tenantId = UUID.randomUUID();
        UUID examinerId = UUID.randomUUID();
        java.time.Instant from = java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS);
        java.time.Instant to = java.time.Instant.now();

        com.pte.scoring.dto.response.ExaminerReportsResponse reports = readRepository.getReports(
                tenantId, examinerId, from, to, "READ_ALOUD", "COMPLETED", UUID.randomUUID());

        assertThat(reports).isNotNull();
        assertThat(reports.summary().totalAssignedCount()).isZero();
        assertThat(reports.taskTypeBreakdowns()).isEmpty();
        assertThat(reports.recentFinalizedItems()).isEmpty();
    }
}
