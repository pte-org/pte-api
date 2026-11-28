package com.pte.practice.internal.service.session;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.exception.PracticeNotEntitledException;
import com.pte.practice.internal.exception.PracticeSessionExpiredException;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.PracticeEntitlementService;
import com.pte.practice.internal.service.PracticeResponseService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-12 and FR-11 on "Nop bai": finish runs the shared entitlement guard (a locked organization gets the same 403 as
 * the other mutations) and refuses an EXPIRED or past-deadline session with the existing 410 exception.
 * Constructor contract: (PracticeSessionRepository, PracticeResponseService, PracticeEntitlementService, Clock).
 */
class PracticeSessionFinishServiceGuardTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final PracticeSessionRepository sessions = mock(PracticeSessionRepository.class);
    private final PracticeResponseService items = mock(PracticeResponseService.class);
    private final PracticeEntitlementService entitlement = mock(PracticeEntitlementService.class);
    private final UUID studentId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final CurrentUser caller = new CurrentUser(studentId, tenantId, List.of("STUDENT"));
    private final PracticeSessionFinishService service = new PracticeSessionFinishService(sessions, items,
            entitlement, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void lockedOrganizationCannotFinishAndTheSessionIsLeftUntouched() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        doThrow(new PracticeNotEntitledException()).when(entitlement).assertUnlocked(eq(caller), any());

        assertThatThrownBy(() -> service.finish(sessionId, caller)).isInstanceOf(PracticeNotEntitledException.class);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        verify(sessions, never()).saveAndFlush(any());
    }

    @Test
    void unlockedOrganizationStillFinishesAnAnsweredSession() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        PracticeResponse answered = new PracticeResponse();
        answered.setStatus(PracticeResponseStatus.ANSWERED);
        when(items.itemsFor(session)).thenReturn(List.of(answered));

        assertThat(service.finish(sessionId, caller)).isTrue();

        verify(entitlement).assertUnlocked(eq(caller), any());
        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.COMPLETED);
    }

    @Test
    void expiredSessionCannotBeFinished() {
        PracticeSession session = session(PracticeSessionStatus.EXPIRED, NOW.minusSeconds(3600));

        assertThatThrownBy(() -> service.finish(sessionId, caller)).isInstanceOf(PracticeSessionExpiredException.class);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.EXPIRED);
        assertThat(session.getCompletedAt()).isNull();
    }

    @Test
    void inProgressSessionPastItsDeadlineIsMarkedExpiredAndRefused() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, NOW.minusSeconds(1));

        assertThatThrownBy(() -> service.finish(sessionId, caller)).isInstanceOf(PracticeSessionExpiredException.class);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.EXPIRED);
        verify(sessions).saveAndFlush(session);
    }

    @Test
    void inProgressSessionWithoutDeadlineIsNeverTreatedAsExpired() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        PracticeResponse answered = new PracticeResponse();
        answered.setStatus(PracticeResponseStatus.ANSWERED);
        when(items.itemsFor(session)).thenReturn(List.of(answered));

        assertThat(service.finish(sessionId, caller)).isTrue();
        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.COMPLETED);
    }

    @Test
    void finishKeepsTheExpiredStatusWhenItAnswersGone() throws NoSuchMethodException {
        Transactional transactional = PracticeSessionFinishService.class
                .getMethod("finish", UUID.class, CurrentUser.class).getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.noRollbackFor()).contains(PracticeSessionExpiredException.class);
    }

    private PracticeSession session(PracticeSessionStatus status, Instant deadline) {
        PracticeSession session = new PracticeSession();
        session.setPublicId(sessionId);
        session.setStudentPublicId(studentId);
        session.setTenantId(tenantId);
        session.setStatus(status);
        session.setKind(PracticeSessionKind.TASK);
        session.setDeadlineAt(deadline);
        when(sessions.findWithLockByPublicIdAndStudentPublicId(sessionId, studentId)).thenReturn(Optional.of(session));
        return session;
    }
}
