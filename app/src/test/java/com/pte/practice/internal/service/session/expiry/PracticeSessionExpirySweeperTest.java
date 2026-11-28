package com.pte.practice.internal.service.session.expiry;

import com.pte.practice.internal.repository.PracticeSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** FR-11: the sweeper asks the repository to expire overdue sessions at the injected clock's now. */
class PracticeSessionExpirySweeperTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final PracticeSessionRepository sessions = mock(PracticeSessionRepository.class);
    private final PracticeSessionExpirySweeper sweeper =
            new PracticeSessionExpirySweeper(sessions, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void sweepExpiresOverdueSessionsAtTheClockInstantAndReturnsTheCount() {
        when(sessions.expireOverdue(NOW)).thenReturn(3);

        assertThat(sweeper.sweep()).isEqualTo(3);
        verify(sessions).expireOverdue(NOW);
    }

    @Test
    void sweepIsAScheduledSpringComponent() throws NoSuchMethodException {
        Method sweep = PracticeSessionExpirySweeper.class.getMethod("sweep");

        assertThat(sweep.isAnnotationPresent(Scheduled.class)).isTrue();
        assertThat(PracticeSessionExpirySweeper.class.isAnnotationPresent(Component.class)).isTrue();
    }
}
