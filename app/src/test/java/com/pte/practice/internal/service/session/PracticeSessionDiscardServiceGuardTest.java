package com.pte.practice.internal.service.session;

import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.exception.PracticeNotEntitledException;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.PracticeEntitlementService;
import com.pte.practice.internal.service.PracticeResponseService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;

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
 * FR-12: "Thoat khong luu" runs the shared entitlement guard like every other practice mutation.
 * Constructor contract: (PracticeSessionRepository, PracticeResponseService, PracticeEntitlementService, Clock).
 */
class PracticeSessionDiscardServiceGuardTest {

    private final PracticeSessionRepository sessions = mock(PracticeSessionRepository.class);
    private final PracticeResponseService items = mock(PracticeResponseService.class);
    private final PracticeEntitlementService entitlement = mock(PracticeEntitlementService.class);
    private final UUID studentId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final CurrentUser caller = new CurrentUser(studentId, tenantId, List.of("STUDENT"));
    private final PracticeSessionDiscardService service = new PracticeSessionDiscardService(sessions, items,
            entitlement, Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void lockedOrganizationCannotDiscardAndTheSessionIsLeftUntouched() {
        PracticeSession session = session();
        doThrow(new PracticeNotEntitledException()).when(entitlement).assertUnlocked(eq(caller), any());

        assertThatThrownBy(() -> service.exitWithoutSaving(sessionId, caller))
                .isInstanceOf(PracticeNotEntitledException.class);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        verify(sessions, never()).saveAndFlush(any());
    }

    @Test
    void unlockedOrganizationStillDiscardsAnEmptySession() {
        PracticeSession session = session();
        when(items.hasProgress(session)).thenReturn(false);

        assertThat(service.exitWithoutSaving(sessionId, caller)).isTrue();

        verify(entitlement).assertUnlocked(eq(caller), any());
        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.DISCARDED);
    }

    private PracticeSession session() {
        PracticeSession session = new PracticeSession();
        session.setPublicId(sessionId);
        session.setStudentPublicId(studentId);
        session.setTenantId(tenantId);
        session.setStatus(PracticeSessionStatus.IN_PROGRESS);
        when(sessions.findWithLockByPublicIdAndStudentPublicId(sessionId, studentId)).thenReturn(Optional.of(session));
        return session;
    }
}
