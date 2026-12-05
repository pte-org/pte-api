package com.pte.practice.internal.service;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.dto.response.PracticeProgressResponse;
import com.pte.practice.internal.repository.PracticeResponseRepository;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.practice.internal.service.mocktest.PracticeMockTestEstimateService;
import com.pte.scoring.ScoringService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * FR-11 / 4-5: only COMPLETED sessions count as "sessions", and only their items count as "answered". DISCARDED,
 * OVERVIEW, EXPIRED and IN_PROGRESS rows never inflate the numbers (resume-list entries are a separate concern).
 * The counts derive from the loaded history (top 100), so only existing repository methods are stubbed.
 */
@ExtendWith(MockitoExtension.class)
class PracticeProgressServiceCompletedOnlyTest {

    @Mock
    private PracticeSessionRepository sessionRepository;
    @Mock
    private PracticeResponseRepository itemRepository;
    @Mock
    private ScoringService scoringService;
    @Mock
    private PracticeMockTestEstimateService estimateService;
    @Mock
    private PracticeScoringStateService scoringStateService;

    private PracticeProgressService service;
    private UUID studentId;
    private final AtomicLong ids = new AtomicLong();

    @BeforeEach
    void setUp() {
        studentId = UUID.randomUUID();
        service = new PracticeProgressService(sessionRepository, itemRepository, scoringService, estimateService,
                scoringStateService,
                Clock.fixed(Instant.parse("2026-11-28T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void sessionsAndAnsweredCountOnlyCompletedSessions() {
        PracticeSession completed = session(PracticeSessionStatus.COMPLETED);
        PracticeSession inProgress = session(PracticeSessionStatus.IN_PROGRESS);
        PracticeSession expired = session(PracticeSessionStatus.EXPIRED);
        PracticeSession discarded = session(PracticeSessionStatus.DISCARDED);
        PracticeSession overview = session(PracticeSessionStatus.OVERVIEW);
        when(sessionRepository.findTop100ByStudentPublicIdAndDeletedFalseOrderByCreatedAtDesc(studentId))
                .thenReturn(List.of(completed, inProgress, expired, discarded, overview));
        lenient().when(sessionRepository.countByStudentPublicIdAndDeletedFalse(studentId)).thenReturn(5L);
        when(itemRepository.findByPracticeSessionIdInAndDeletedFalseOrderByPracticeSessionIdAscOrderIndexAsc(anyList()))
                .thenReturn(List.of(answered(completed), answered(completed), answered(inProgress),
                        answered(expired), answered(discarded), answered(overview)));

        PracticeProgressResponse response = service.getProgress(studentId);

        assertThat(response.completedSessions()).isEqualTo(1);
        assertThat(response.totalSessions()).isEqualTo(1);
        assertThat(response.answeredItems()).isEqualTo(2);
    }

    @Test
    void historyWithoutAnyCompletedSessionCountsNothing() {
        PracticeSession expired = session(PracticeSessionStatus.EXPIRED);
        PracticeSession discarded = session(PracticeSessionStatus.DISCARDED);
        when(sessionRepository.findTop100ByStudentPublicIdAndDeletedFalseOrderByCreatedAtDesc(studentId))
                .thenReturn(List.of(expired, discarded));
        lenient().when(sessionRepository.countByStudentPublicIdAndDeletedFalse(studentId)).thenReturn(2L);
        when(itemRepository.findByPracticeSessionIdInAndDeletedFalseOrderByPracticeSessionIdAscOrderIndexAsc(anyList()))
                .thenReturn(List.of(answered(expired), answered(discarded)));

        PracticeProgressResponse response = service.getProgress(studentId);

        assertThat(response.totalSessions()).isZero();
        assertThat(response.completedSessions()).isZero();
        assertThat(response.answeredItems()).isZero();
    }

    private PracticeSession session(PracticeSessionStatus status) {
        PracticeSession session = new PracticeSession();
        session.setId(ids.incrementAndGet());
        session.setPublicId(UUID.randomUUID());
        session.setStudentPublicId(studentId);
        session.setProductCode("PTE_CORE_PRACTICE");
        session.setTitle("PTE Core Practice");
        session.setStatus(status);
        return session;
    }

    private PracticeResponse answered(PracticeSession session) {
        PracticeResponse item = new PracticeResponse();
        item.setPracticeSessionId(session.getId());
        item.setStatus(PracticeResponseStatus.ANSWERED);
        item.setSavedPayload("answer");
        return item;
    }
}
