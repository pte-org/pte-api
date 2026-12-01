package com.pte.practice;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.exception.PracticeNotEntitledException;
import com.pte.practice.internal.repository.PracticeResponseRepository;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.PracticeEntitlementService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

/**
 * FR-12 / 4-3: the practice media upload-sign check calls the shared entitlement guard, so a locked organization
 * gets the same 403 as the other practice mutations.
 * Constructor contract: (PracticeSessionRepository, PracticeResponseRepository, PracticeEntitlementService, Clock).
 */
@ExtendWith(MockitoExtension.class)
class PracticeMediaBindingServiceEntitlementTest {

    @Mock
    private PracticeSessionRepository sessionRepository;
    @Mock
    private PracticeResponseRepository itemRepository;
    @Mock
    private PracticeEntitlementService entitlement;

    private PracticeMediaBindingService service;
    private UUID sessionId;
    private UUID itemId;
    private UUID studentId;
    private CurrentUser caller;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-11-28T10:00:00Z");
        sessionId = UUID.randomUUID();
        itemId = UUID.randomUUID();
        studentId = UUID.randomUUID();
        caller = new CurrentUser(studentId, null, List.of("STUDENT"));
        service = new PracticeMediaBindingService(sessionRepository, itemRepository, entitlement,
                Clock.fixed(now, ZoneOffset.UTC));
        PracticeSession session = new PracticeSession();
        session.setId(42L);
        session.setPublicId(sessionId);
        session.setStudentPublicId(studentId);
        session.setStatus(PracticeSessionStatus.IN_PROGRESS);
        session.setDeadlineAt(now.plusSeconds(120));
        PracticeResponse item = new PracticeResponse();
        item.setPublicId(itemId);
        item.setPracticeSessionId(42L);
        item.setRendererKey("READ_ALOUD_V1");
        item.setStatus(PracticeResponseStatus.PENDING);
        lenient().when(sessionRepository.findByPublicIdAndStudentPublicIdAndDeletedFalse(sessionId, studentId))
                .thenReturn(Optional.of(session));
        lenient().when(itemRepository.findByPublicIdAndPracticeSessionIdAndDeletedFalse(itemId, 42L))
                .thenReturn(Optional.of(item));
    }

    @Test
    void lockedOrganizationCannotSignAnUpload() {
        doThrow(new PracticeNotEntitledException()).when(entitlement).assertUnlocked(any(), any());

        assertThatThrownBy(() -> service.assertCanUseResponseAudio(sessionId, itemId, caller))
                .isInstanceOf(PracticeNotEntitledException.class);
    }

    @Test
    void unlockedOrganizationStillGetsTheBindingAndTheGuardWasAsked() {
        assertThatCode(() -> service.assertCanUseResponseAudio(sessionId, itemId, caller))
                .doesNotThrowAnyException();

        verify(entitlement).assertUnlocked(any(), any());
    }
}
