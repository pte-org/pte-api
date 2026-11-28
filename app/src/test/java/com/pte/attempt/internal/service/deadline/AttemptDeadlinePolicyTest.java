package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.billing.BillingSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * FR-01: the server-side deadline of an attempt is its {@code examEndTime} (the only end-time field the entity has;
 * there is no per-attempt extension field today) plus the grace from the platform setting
 * {@code exam_answer_grace_seconds}, read through {@code BillingSettingsService.examAnswerGraceSeconds(120)}.
 */
@ExtendWith(MockitoExtension.class)
class AttemptDeadlinePolicyTest {

    private static final Instant END = Instant.parse("2026-11-28T10:00:00Z");

    @Mock
    private BillingSettingsService settings;

    @BeforeEach
    void defaultGrace() {
        lenient().when(settings.examAnswerGraceSeconds(120)).thenReturn(120);
    }

    private AttemptDeadlinePolicy policyAt(Instant now) {
        return new AttemptDeadlinePolicy(settings, Clock.fixed(now, ZoneOffset.UTC));
    }

    private ExamAttempt attemptEndingAt(Instant end) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setExamEndTime(end);
        return attempt;
    }

    @Test
    void theDeadlineIsTheExamEndTimePlusTheConfiguredGrace() {
        assertThat(policyAt(END).deadline(attemptEndingAt(END))).contains(END.plusSeconds(120));
    }

    @Test
    void aChangedSettingMovesTheDeadline() {
        when(settings.examAnswerGraceSeconds(120)).thenReturn(30);

        assertThat(policyAt(END).deadline(attemptEndingAt(END))).contains(END.plusSeconds(30));
        assertThat(policyAt(END).grace()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void anAttemptWithoutAnEndTimeHasNoDeadlineAndIsNeverPastIt() {
        ExamAttempt attempt = attemptEndingAt(null);

        assertThat(policyAt(END.plusSeconds(86_400)).deadline(attempt)).isEmpty();
        assertThat(policyAt(END.plusSeconds(86_400)).isPastDeadline(attempt)).isFalse();
    }

    @Test
    void insideTheExamAndInsideTheGraceIsNotPastTheDeadline() {
        assertThat(policyAt(END.minusSeconds(60)).isPastDeadline(attemptEndingAt(END))).isFalse();
        assertThat(policyAt(END.plusSeconds(119)).isPastDeadline(attemptEndingAt(END))).isFalse();
    }

    @Test
    void exactlyAtTheGraceBoundaryIsStillAllowed() {
        assertThat(policyAt(END.plusSeconds(120)).isPastDeadline(attemptEndingAt(END))).isFalse();
    }

    @Test
    void oneSecondAfterTheGraceBoundaryIsPastTheDeadline() {
        assertThat(policyAt(END.plusSeconds(121)).isPastDeadline(attemptEndingAt(END))).isTrue();
    }
}
