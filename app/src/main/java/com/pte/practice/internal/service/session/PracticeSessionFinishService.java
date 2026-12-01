package com.pte.practice.internal.service.session;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.domain.enums.PracticeTimingMode;
import com.pte.practice.internal.exception.PracticeSessionException;
import com.pte.practice.internal.exception.PracticeSessionNotFoundException;
import com.pte.practice.internal.exception.PracticeSessionExpiredException;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.PracticeEntitlementService;
import com.pte.practice.internal.service.PracticeResponseService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * "Nộp bài": ends a task or skill session, or an untimed mock test, early. The student may stop after some questions;
 * the questions not reached are marked skipped (a mock test's estimate counts them as zero) and the session completes,
 * which opens its review. A timed mock test keeps the exam's fixed flow and ends with its clock, and a session with no
 * answer has nothing to submit. Repeating the call on a completed session is harmless.
 */
@Service
public class PracticeSessionFinishService {

    private final PracticeSessionRepository sessionRepository;
    private final PracticeResponseService itemService;
    private final PracticeEntitlementService entitlementService;
    private final Clock clock;

    public PracticeSessionFinishService(PracticeSessionRepository sessionRepository,
            PracticeResponseService itemService, PracticeEntitlementService entitlementService, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.itemService = itemService;
        this.entitlementService = entitlementService;
        this.clock = clock;
    }

    /** True when the session is now completed; false when it cannot be submitted (timed mock test, nothing answered). */
    @Transactional(noRollbackFor = PracticeSessionExpiredException.class)
    public boolean finish(UUID sessionPublicId, CurrentUser caller) {
        PracticeSession session = sessionRepository.findWithLockByPublicIdAndStudentPublicId(sessionPublicId, caller.userId())
                .orElseThrow(PracticeSessionNotFoundException::new);
        entitlementService.assertUnlocked(caller, session.getTenantId());
        if (session.getStatus() == PracticeSessionStatus.COMPLETED) {
            return true;
        }
        // Check if past deadline
        Instant now = clock.instant();
        if (isPastDeadline(session, now) || session.getStatus() == PracticeSessionStatus.EXPIRED) {
            session.setStatus(PracticeSessionStatus.EXPIRED);
            sessionRepository.saveAndFlush(session);
            throw new PracticeSessionExpiredException();
        }
        boolean open = session.getStatus() == PracticeSessionStatus.IN_PROGRESS;
        boolean answered = itemService.itemsFor(session).stream()
                .anyMatch(item -> item.getStatus() == PracticeResponseStatus.ANSWERED);
        boolean timedMock = session.effectiveKind() == PracticeSessionKind.MOCK_TEST
                && session.effectiveTimingMode() == PracticeTimingMode.TIMED;
        if (!open || timedMock || !answered) {
            return false;
        }
        for (PracticeResponse item : itemService.itemsFor(session)) {
            if (item.getStatus() == PracticeResponseStatus.PENDING) {
                itemService.skip(item, now);
            }
        }
        session.setStatus(PracticeSessionStatus.COMPLETED);
        session.setCompletedAt(now);
        session.setLastActivityAt(now);
        sessionRepository.saveAndFlush(session);
        return true;
    }

    private boolean isPastDeadline(PracticeSession session, Instant now) {
        Instant deadline = session.getDeadlineAt();
        return deadline != null && !now.isBefore(deadline);
    }
}
