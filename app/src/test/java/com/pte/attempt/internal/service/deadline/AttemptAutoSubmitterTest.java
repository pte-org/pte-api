package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.internal.repository.AttemptAnswerRepository;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-01 sweeper, per-attempt step. {@code autoSubmitIfOverdue(attemptId)} runs in its own transaction, locks the
 * attempt ({@code findWithLockById}), and submits it through {@code ExamAttempt.submit(now)} (same path as a manual
 * submit, so the {@code AttemptSubmittedEvent} and scoring ingest still happen). Returns {@code true} only when this
 * call performed the submit. It must not submit an attempt that is no longer IN_PROGRESS (idempotent against a racing
 * manual submit or a second sweep), one that is not past {@code examEndTime + grace}, or one that had an answer saved
 * within the last grace window ({@code AttemptAnswerRepository.findLastSavedAt(attemptId)}).
 */
@ExtendWith(MockitoExtension.class)
class AttemptAutoSubmitterTest {

    private static final Instant END = Instant.parse("2026-11-28T10:00:00Z");
    private static final Instant NOW = END.plusSeconds(600);

    @Mock
    private ExamAttemptRepository attempts;
    @Mock
    private AttemptAnswerRepository answers;
    @Mock
    private BillingSettingsService settings;

    private AttemptAutoSubmitter submitter;

    @BeforeEach
    void setUp() {
        lenient().when(settings.examAnswerGraceSeconds(120)).thenReturn(120);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        submitter = new AttemptAutoSubmitter(attempts, answers, new AttemptDeadlinePolicy(settings, clock), clock);
    }

    private ExamAttempt inProgress(Instant end) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(9L);
        attempt.begin(END.minusSeconds(3600));
        attempt.setExamEndTime(end);
        lenient().when(attempts.findWithLockById(9L)).thenReturn(Optional.of(attempt));
        return attempt;
    }

    @Test
    void anOverdueAttemptWithNoRecentSaveIsSubmittedOnce() {
        ExamAttempt attempt = inProgress(END);
        when(answers.findLastSavedAt(9L)).thenReturn(Optional.of(END.minusSeconds(300)));

        boolean submitted = submitter.autoSubmitIfOverdue(9L);

        assertThat(submitted).isTrue();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getSubmittedAt()).isEqualTo(NOW);
        verify(attempts).save(attempt);
    }

    @Test
    void anOverdueAttemptThatNeverSavedAnythingIsSubmitted() {
        ExamAttempt attempt = inProgress(END);
        when(answers.findLastSavedAt(9L)).thenReturn(Optional.empty());

        assertThat(submitter.autoSubmitIfOverdue(9L)).isTrue();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
    }

    @Test
    void anAttemptThatSavedWithinTheGraceWindowIsSkippedForNow() {
        ExamAttempt attempt = inProgress(END);
        when(answers.findLastSavedAt(9L)).thenReturn(Optional.of(NOW.minusSeconds(30)));

        assertThat(submitter.autoSubmitIfOverdue(9L)).isFalse();

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
        verify(attempts, never()).save(any());
    }

    @Test
    void anAttemptStillInsideItsDeadlineIsNotSubmitted() {
        ExamAttempt attempt = inProgress(NOW.minusSeconds(60));

        assertThat(submitter.autoSubmitIfOverdue(9L)).isFalse();

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
        verify(attempts, never()).save(any());
    }

    @Test
    void anAlreadySubmittedAttemptIsLeftAloneSoASecondRunIsANoOp() {
        ExamAttempt attempt = inProgress(END);
        attempt.submit(END.plusSeconds(10));

        assertThat(submitter.autoSubmitIfOverdue(9L)).isFalse();

        assertThat(attempt.getSubmittedAt()).isEqualTo(END.plusSeconds(10));
        verify(attempts, never()).save(any());
    }

    @Test
    void aCreatedAttemptIsNeverAutoSubmitted() {
        ExamAttempt attempt = inProgress(END);
        attempt.setStatus(AttemptStatus.CREATED);

        assertThat(submitter.autoSubmitIfOverdue(9L)).isFalse();

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.CREATED);
        verify(attempts, never()).save(any());
    }
}
