package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.service.cache.ExamItemView;

import java.util.List;
import java.util.Set;

/**
 * How long each part of an attempt lasts. Reading and Listening share one clock across their items: the part time
 * copied from the template at start, or, for exams whose template set none, the sum of their items' own seconds.
 * Speaking and Writing items keep their own times. The whole-attempt end time and the per-part clocks both come from
 * here, so they cannot disagree.
 */
public final class PartBudgets {

    public static final String READING = "READING";
    public static final String LISTENING = "LISTENING";
    /** Parts whose items share one clock instead of each having its own. */
    public static final Set<String> SHARED_CLOCK_SECTIONS = Set.of(READING, LISTENING);

    private PartBudgets() {
    }

    public static boolean isSharedClock(String section) {
        return SHARED_CLOCK_SECTIONS.contains(section);
    }

    /** Seconds the whole {@code section} lasts in this attempt. */
    public static long sectionSeconds(ExamAttempt attempt, String section, List<ExamItemView> items) {
        Integer pinned = READING.equals(section) ? attempt.getReadingBudgetSeconds()
                : LISTENING.equals(section) ? attempt.getListeningBudgetSeconds() : null;
        if (pinned != null) {
            return pinned;
        }
        return items.stream()
                .filter(item -> section.equals(item.section()))
                .mapToLong(item -> (long) item.prepSeconds() + item.responseSeconds())
                .sum();
    }

    /** Seconds the whole attempt lasts: own-clock items one by one, shared-clock parts once each. */
    public static long totalSeconds(ExamAttempt attempt, List<ExamItemView> items) {
        long ownClock = items.stream()
                .filter(item -> !isSharedClock(item.section()))
                .mapToLong(item -> (long) item.prepSeconds() + item.responseSeconds())
                .sum();
        long shared = SHARED_CLOCK_SECTIONS.stream()
                .filter(section -> items.stream().anyMatch(item -> section.equals(item.section())))
                .mapToLong(section -> sectionSeconds(attempt, section, items))
                .sum();
        return ownClock + shared;
    }
}
