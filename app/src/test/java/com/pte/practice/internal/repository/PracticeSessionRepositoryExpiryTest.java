package com.pte.practice.internal.repository;

import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FR-11 / H5: {@code expireOverdue(now)} flips only IN_PROGRESS rows whose deadline is set and strictly before now.
 * Rows with a null deadline (all existing rows) and rows with a future deadline are never touched, and non-IN_PROGRESS
 * rows keep their status.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:practice-session-expiry;DB_CLOSE_DELAY=-1"
})
@ContextConfiguration(classes = PracticeSessionRepositoryExpiryTest.PracticeJpaConfiguration.class)
class PracticeSessionRepositoryExpiryTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = PracticeSession.class)
    @EnableJpaRepositories(basePackageClasses = PracticeSessionRepository.class)
    static class PracticeJpaConfiguration {
    }

    @Autowired
    private PracticeSessionRepository sessions;
    @Autowired
    private EntityManager entityManager;

    @Test
    void expiresOnlyInProgressSessionsWhoseDeadlineIsSetAndPast() {
        PracticeSession overdue = save(PracticeSessionStatus.IN_PROGRESS, NOW.minusSeconds(1));
        PracticeSession noDeadline = save(PracticeSessionStatus.IN_PROGRESS, null);
        PracticeSession future = save(PracticeSessionStatus.IN_PROGRESS, NOW.plusSeconds(60));
        PracticeSession overdueButCompleted = save(PracticeSessionStatus.COMPLETED, NOW.minusSeconds(60));
        PracticeSession overdueOverview = save(PracticeSessionStatus.OVERVIEW, NOW.minusSeconds(60));
        entityManager.flush();

        int expired = sessions.expireOverdue(NOW);
        entityManager.clear();

        assertThat(expired).isEqualTo(1);
        assertThat(statusOf(overdue)).isEqualTo(PracticeSessionStatus.EXPIRED);
        assertThat(statusOf(noDeadline)).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        assertThat(statusOf(future)).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        assertThat(statusOf(overdueButCompleted)).isEqualTo(PracticeSessionStatus.COMPLETED);
        assertThat(statusOf(overdueOverview)).isEqualTo(PracticeSessionStatus.OVERVIEW);
    }

    @Test
    void secondSweepFindsNothingMore() {
        save(PracticeSessionStatus.IN_PROGRESS, NOW.minusSeconds(5));
        entityManager.flush();

        assertThat(sessions.expireOverdue(NOW)).isEqualTo(1);
        assertThat(sessions.expireOverdue(NOW)).isZero();
    }

    private PracticeSessionStatus statusOf(PracticeSession session) {
        return sessions.findById(session.getId()).orElseThrow().getStatus();
    }

    private PracticeSession save(PracticeSessionStatus status, Instant deadline) {
        PracticeSession session = new PracticeSession();
        session.setStudentPublicId(UUID.randomUUID());
        session.setTenantId(UUID.randomUUID());
        session.setProductCode("PTE_ACADEMIC");
        session.setTitle("Expiry");
        session.setCatalogVersion("test");
        session.setStartIdempotencyKey(UUID.randomUUID().toString());
        session.setStartRequestHash("test");
        session.setStatus(status);
        session.setDeadlineAt(deadline);
        return sessions.saveAndFlush(session);
    }
}
