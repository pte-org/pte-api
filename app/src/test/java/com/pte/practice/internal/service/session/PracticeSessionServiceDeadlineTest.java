package com.pte.practice.internal.service.session;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.domain.enums.PracticeTimingMode;
import com.pte.practice.internal.dto.request.PracticeSessionActionRequest;
import com.pte.practice.internal.exception.PracticeNotEntitledException;
import com.pte.practice.internal.exception.PracticeSessionExpiredException;
import com.pte.practice.internal.mapper.PracticeSessionResponseMapper;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.PracticeCatalogService;
import com.pte.practice.internal.service.PracticeEntitlementService;
import com.pte.practice.internal.service.PracticeResponseService;
import com.pte.practice.internal.service.mocktest.PracticeMockTestService;
import com.pte.shared.idempotency.IdempotencyDecision;
import com.pte.shared.idempotency.IdempotencyKeyService;
import com.pte.shared.idempotency.IdempotencyOutcome;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-11 / FR-12 on {@link PracticeSessionService}: begin stamps a deadline (free practice 24h; timed mock test = estimated
 * duration + 30 min, falling back to 24h when the duration is unknown), expired sessions stay readable but reject
 * mutations, and a locked organization's read or poll does not re-dispatch AI scoring.
 *
 * <p>New symbol: {@code PracticeMockTestService.estimatedMinutesOf(Long mockTestId)} returning a nullable
 * {@code Integer} (null = unknown), because the mock test's duration is only held on
 * {@code PracticeMockTest.estimatedMinutes} and there is no by-id accessor today.
 */
class PracticeSessionServiceDeadlineTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final PracticeSessionRepository sessions = mock(PracticeSessionRepository.class);
    private final IdempotencyKeyService idempotency = mock(IdempotencyKeyService.class);
    private final PracticeCatalogService catalog = mock(PracticeCatalogService.class);
    private final PracticeEntitlementService entitlement = mock(PracticeEntitlementService.class);
    private final PracticeResponseService items = mock(PracticeResponseService.class);
    private final PracticeSessionResponseMapper mapper = mock(PracticeSessionResponseMapper.class);
    private final PracticeMockTestService mockTests = mock(PracticeMockTestService.class);
    private final UUID studentId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final CurrentUser caller = new CurrentUser(studentId, tenantId, List.of("STUDENT"));
    private PracticeSessionService service;

    @BeforeEach
    void setUp() {
        when(idempotency.begin(any(), any(), any(), any(), any()))
                .thenReturn(new IdempotencyDecision(IdempotencyOutcome.NEW, null));
        when(sessions.saveAndFlush(any(PracticeSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new PracticeSessionService(sessions, mock(PracticeSessionPersistenceService.class), idempotency,
                catalog, entitlement, items, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
        service.setMockTestService(mockTests);
    }

    @Test
    void beginOfFreePracticeSetsA24HourDeadline() {
        PracticeSession session = overview(PracticeSessionKind.TASK);

        service.begin(sessionId, new PracticeSessionActionRequest(0L), "begin-1", caller);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        assertThat(session.getDeadlineAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void beginOfASkillSessionSetsA24HourDeadline() {
        PracticeSession session = overview(PracticeSessionKind.SKILL);

        service.begin(sessionId, new PracticeSessionActionRequest(0L), "begin-1", caller);

        assertThat(session.getDeadlineAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void beginOfAMockTestSetsEstimatedDurationPlusThirtyMinutes() {
        PracticeSession session = overview(PracticeSessionKind.MOCK_TEST);
        session.setMockTestId(77L);
        session.setTimingMode(PracticeTimingMode.TIMED);
        when(mockTests.estimatedMinutesOf(77L)).thenReturn(120);

        service.begin(sessionId, new PracticeSessionActionRequest(0L), "begin-1", caller);

        assertThat(session.getDeadlineAt()).isEqualTo(NOW.plus(Duration.ofMinutes(150)));
    }

    @Test
    void beginOfAMockTestWithUnknownDurationFallsBackTo24Hours() {
        PracticeSession session = overview(PracticeSessionKind.MOCK_TEST);
        session.setMockTestId(77L);
        session.setTimingMode(PracticeTimingMode.TIMED);
        when(mockTests.estimatedMinutesOf(77L)).thenReturn(null);

        service.begin(sessionId, new PracticeSessionActionRequest(0L), "begin-1", caller);

        assertThat(session.getDeadlineAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void expiredSessionRejectsMutationsWithTheExistingGoneException() {
        PracticeSession session = session(PracticeSessionStatus.EXPIRED, NOW.minusSeconds(60));

        assertThatThrownBy(() -> service.skip(sessionId, UUID.randomUUID(), new PracticeSessionActionRequest(0L),
                "skip-1", caller)).isInstanceOf(PracticeSessionExpiredException.class);

        assertThat(session.getStatus()).isEqualTo(PracticeSessionStatus.EXPIRED);
    }

    @Test
    void expiredSessionStaysReadable() {
        PracticeSession session = session(PracticeSessionStatus.EXPIRED, NOW.minusSeconds(60));
        when(sessions.findByPublicIdAndStudentPublicIdAndDeletedFalse(sessionId, studentId))
                .thenReturn(Optional.of(session));

        service.get(sessionId, caller);

        verify(mapper).toResponse(session);
    }

    @Test
    void getDoesNotRedispatchScoringWhileTheOrganizationIsLocked() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        when(sessions.findByPublicIdAndStudentPublicIdAndDeletedFalse(sessionId, studentId))
                .thenReturn(Optional.of(session));
        doThrow(new PracticeNotEntitledException()).when(entitlement).assertUnlocked(any(), any());

        service.get(sessionId, caller);

        verify(items, never()).recoverScoring(any(PracticeSession.class), any(Instant.class));
        verify(mapper).toResponse(session);
    }

    @Test
    void getStillRecoversScoringForAnUnlockedOrganization() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        when(sessions.findByPublicIdAndStudentPublicIdAndDeletedFalse(sessionId, studentId))
                .thenReturn(Optional.of(session));

        service.get(sessionId, caller);

        verify(items).recoverScoring(session, NOW);
    }

    @Test
    void itemResultPollDoesNotRedispatchScoringWhileTheOrganizationIsLocked() {
        PracticeSession session = session(PracticeSessionStatus.IN_PROGRESS, null);
        PracticeResponse item = new PracticeResponse();
        UUID itemId = UUID.randomUUID();
        when(sessions.findByPublicIdAndStudentPublicIdAndDeletedFalse(sessionId, studentId))
                .thenReturn(Optional.of(session));
        when(items.findForUpdate(session, itemId)).thenReturn(item);
        doThrow(new PracticeNotEntitledException()).when(entitlement).assertUnlocked(any(), any());

        service.itemResult(sessionId, itemId, caller);

        verify(items, never()).recoverScoring(any(PracticeSession.class), any(PracticeResponse.class),
                any(Instant.class));
    }

    private PracticeSession overview(PracticeSessionKind kind) {
        PracticeSession session = session(PracticeSessionStatus.OVERVIEW, null);
        session.setKind(kind);
        session.setSelectedTaskTypes("MC_READING_SINGLE");
        session.setClientCapabilities("OPTION_SELECTION");
        return session;
    }

    private PracticeSession session(PracticeSessionStatus status, Instant deadline) {
        PracticeSession session = new PracticeSession();
        session.setId(42L);
        session.setPublicId(sessionId);
        session.setStudentPublicId(studentId);
        session.setTenantId(tenantId);
        session.setProductCode("PTE_CORE_PRACTICE");
        session.setStatus(status);
        session.setVersion(0L);
        session.setDeadlineAt(deadline);
        when(sessions.findWithLockByPublicIdAndStudentPublicId(sessionId, studentId)).thenReturn(Optional.of(session));
        return session;
    }
}
