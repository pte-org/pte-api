package com.pte.attempt.internal.listener;

import com.pte.TestClocks;
import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.session.dto.event.SessionClosedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RF-18 (decision, least invasive): an attempt that is still CREATED (the student never started it) when its session
 * closes is KEPT, not deleted or rolled back, and stays {@code CREATED} (it is not "submitted": nothing was answered
 * and no {@code AttemptSubmittedEvent} may fire). It is marked as a no-show with the existing grading-exclusion pair
 * {@code gradingExcluded = true} and {@code gradingExclusionReason = "NOT_STARTED"}, so grading coverage reports it as
 * left out for a clear reason instead of as an unexplained gap. The change is saved through {@code saveAll}.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SessionClosedAttemptSubmitterNotStartedTest {

    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();

    @Mock
    private ExamAttemptRepository attempts;

    private SessionClosedAttemptSubmitter submitter() {
        return new SessionClosedAttemptSubmitter(attempts, TestClocks.fixed());
    }

    private ExamAttempt created(boolean deleted) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setSessionPublicId(sessionId);
        attempt.setTenantId(tenantId);
        attempt.setStatus(AttemptStatus.CREATED);
        attempt.setDeleted(deleted);
        return attempt;
    }

    @Test
    void aNeverStartedAttemptIsKeptAndMarkedAsNotStartedWhenTheSessionCloses() {
        ExamAttempt neverStarted = created(false);
        when(attempts.findBySessionPublicIdAndTenantIdAndStatus(sessionId, tenantId, AttemptStatus.CREATED))
                .thenReturn(List.of(neverStarted));

        submitter().onSessionClosed(new SessionClosedEvent(sessionId, tenantId));

        assertThat(neverStarted.getStatus()).isEqualTo(AttemptStatus.CREATED);
        assertThat(neverStarted.getSubmittedAt()).isNull();
        assertThat(neverStarted.isDeleted()).isFalse();
        assertThat(neverStarted.isGradingExcluded()).isTrue();
        assertThat(neverStarted.getGradingExclusionReason()).isEqualTo("NOT_STARTED");
        verify(attempts).saveAll(List.of(neverStarted));
    }

    @Test
    void aDeletedNeverStartedAttemptIsLeftAlone() {
        ExamAttempt deleted = created(true);
        when(attempts.findBySessionPublicIdAndTenantIdAndStatus(sessionId, tenantId, AttemptStatus.CREATED))
                .thenReturn(List.of(deleted));

        submitter().onSessionClosed(new SessionClosedEvent(sessionId, tenantId));

        assertThat(deleted.isGradingExcluded()).isFalse();
    }
}
