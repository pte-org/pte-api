package com.pte.attempt.internal.service;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.service.cache.ExamItemView;
import com.pte.attempt.internal.service.deadline.PartBudgets;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Reading and Listening share one clock per part, sized by the part time the attempt copied from its template. */
class TimerServicePartBudgetTest {

    private static final Instant NOW = com.pte.TestClocks.fixed().instant();

    private final TimerService timerService = new TimerService(com.pte.TestClocks.fixed());

    private final ExamItemView speaking = FakeExam.view(0, "SPEAKING", "READ_ALOUD", 35, 40);
    private final ExamItemView reading = FakeExam.view(1, "READING", "MC_READING_SINGLE", 0, 0);
    private final ExamItemView summarize = FakeExam.view(2, "LISTENING", "SUMMARIZE_SPOKEN_TEXT", 0, 600);
    private final ExamItemView listening = FakeExam.view(3, "LISTENING", "MC_LISTENING_SINGLE", 0, 20);
    private final List<ExamItemView> items = List.of(speaking, reading, summarize, listening);

    private ExamAttempt attemptWithPartTimes() {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setReadingBudgetSeconds(1800);
        attempt.setListeningBudgetSeconds(1920);
        return attempt;
    }

    @Test
    void reading_countsDownFromThePartTime_notFromItsItemsThatSumToZero() {
        ExamAttempt attempt = attemptWithPartTimes();
        timerService.startTask(attempt, reading, items);
        attempt.setSectionStartedAt(NOW.minusSeconds(100));

        assertThat(timerService.resolveEffectivePrepSeconds(reading)).isZero();
        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, reading, items)).isEqualTo(1700);
    }

    @Test
    void listening_isOneSharedClock_withSummarizeSpokenTextInsideIt() {
        ExamAttempt attempt = attemptWithPartTimes();
        timerService.startTask(attempt, summarize, items);
        attempt.setSectionStartedAt(NOW.minusSeconds(500));
        timerService.startTask(attempt, listening, items);

        assertThat(attempt.getSectionStartedAt()).isEqualTo(NOW.minusSeconds(500));
        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, summarize, items)).isEqualTo(1420);
        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, listening, items)).isEqualTo(1420);
    }

    @Test
    void aPartNotReachedYet_offersItsWholeTime() {
        ExamAttempt attempt = attemptWithPartTimes();
        timerService.startTask(attempt, reading, items);
        attempt.setSectionStartedAt(NOW.minusSeconds(100));

        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, listening, items)).isEqualTo(1920);
    }

    @Test
    void remainingTimeNeverGoesBelowZero() {
        ExamAttempt attempt = attemptWithPartTimes();
        timerService.startTask(attempt, reading, items);
        attempt.setSectionStartedAt(NOW.minusSeconds(5000));

        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, reading, items)).isZero();
    }

    @Test
    void anExamWithoutPartTimes_sumsTheItemsOfEachPartAsBefore() {
        ExamAttempt attempt = new ExamAttempt();

        assertThat(PartBudgets.sectionSeconds(attempt, "LISTENING", items)).isEqualTo(620);
        assertThat(PartBudgets.totalSeconds(attempt, items)).isEqualTo(75 + 0 + 620);
    }

    @Test
    void theWholeAttempt_isSpeakingItemsPlusEachSharedPartOnce() {
        assertThat(PartBudgets.totalSeconds(attemptWithPartTimes(), items)).isEqualTo(75 + 1800 + 1920);
    }

    @Test
    void speakingKeepsItsOwnPerItemTimes() {
        ExamAttempt attempt = attemptWithPartTimes();
        timerService.startTask(attempt, speaking, items);

        assertThat(timerService.resolveEffectivePrepSeconds(speaking)).isEqualTo(35);
        assertThat(timerService.resolveEffectiveResponseSeconds(attempt, speaking, items)).isEqualTo(40);
        assertThat(attempt.getSectionStartedAt()).isNull();
    }
}
