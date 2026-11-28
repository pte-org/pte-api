package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.billing.BillingSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-01 sweeper, pattern of {@code SessionAutoCloseWorker}. Candidates are IN_PROGRESS attempts whose
 * {@code examEndTime} is before {@code now - grace} ({@code ExamAttemptRepository.findInProgressIdsWithExamEndBefore});
 * each is re-checked and submitted by {@link AttemptAutoSubmitter#autoSubmitIfOverdue}. The sweep returns how many
 * attempts this run actually submitted.
 */
@ExtendWith(MockitoExtension.class)
class AttemptDeadlineSweeperTest {

    private static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");

    @Mock
    private ExamAttemptRepository attempts;
    @Mock
    private AttemptAutoSubmitter submitter;
    @Mock
    private BillingSettingsService settings;

    private AttemptDeadlineSweeper sweeper;

    @BeforeEach
    void setUp() {
        lenient().when(settings.examAnswerGraceSeconds(120)).thenReturn(120);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        sweeper = new AttemptDeadlineSweeper(attempts, new AttemptDeadlinePolicy(settings, clock), submitter, clock);
    }

    @Test
    void queriesForAttemptsWhoseEndTimeIsOlderThanTheGraceAndCountsTheOnesItSubmitted() {
        when(attempts.findInProgressIdsWithExamEndBefore(NOW.minusSeconds(120))).thenReturn(List.of(1L, 2L, 3L));
        when(submitter.autoSubmitIfOverdue(1L)).thenReturn(true);
        when(submitter.autoSubmitIfOverdue(2L)).thenReturn(false);
        when(submitter.autoSubmitIfOverdue(3L)).thenReturn(true);

        assertThat(sweeper.sweepOverdueAttempts()).isEqualTo(2);
    }

    @Test
    void oneFailingAttemptDoesNotStopTheOthers() {
        when(attempts.findInProgressIdsWithExamEndBefore(NOW.minusSeconds(120))).thenReturn(List.of(1L, 2L));
        when(submitter.autoSubmitIfOverdue(1L)).thenThrow(new IllegalStateException("locked"));
        when(submitter.autoSubmitIfOverdue(2L)).thenReturn(true);

        assertThat(sweeper.sweepOverdueAttempts()).isEqualTo(1);
        verify(submitter).autoSubmitIfOverdue(2L);
    }

    @Test
    void aSecondSweepAfterEveryoneWasSubmittedDoesNothing() {
        when(attempts.findInProgressIdsWithExamEndBefore(NOW.minusSeconds(120))).thenReturn(List.of());

        assertThat(sweeper.sweepOverdueAttempts()).isZero();
        org.mockito.Mockito.verifyNoInteractions(submitter);
    }
}
