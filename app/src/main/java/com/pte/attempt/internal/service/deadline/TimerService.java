package com.pte.attempt.internal.service;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.service.cache.ExamItemView;
import com.pte.attempt.internal.service.deadline.PartBudgets;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

/**
 * The client owns the whole-attempt countdown and auto-submit UX — there is
 * no server-side deadline enforcement (prep/response windows, a `/timer`
 * poll endpoint). What remains here has no other home: resetting per-task
 * replay counters when a new task starts, and tracking the shared clock of
 * the Reading and Listening parts so {@link #resolveEffectiveResponseSeconds}
 * can hand the client a correct live value on every per-task fetch — no
 * absolute deadline, no polling required.
 *
 * <p>Reading and Listening items (Summarize Spoken Text included) share one
 * clock across their part, sized by {@link PartBudgets#sectionSeconds}: the
 * part time copied from the template at start, or the sum of the part's item
 * seconds for exams whose template set none. Speaking and Writing items keep
 * their own prep and response times.
 */
@Service
public class TimerService {

    private final Clock clock;

    public TimerService(Clock clock) {
        this.clock = clock;
    }

    /**
     * Resets the per-task bookkeeping {@code startTask} owns (replay counters,
     * shared-clock tracking) — called whenever {@code attempt}'s current task
     * changes, so this must run BEFORE {@link #resolveEffectivePrepSeconds}/
     * {@link #resolveEffectiveResponseSeconds} are read for {@code item}.
     */
    public void startTask(ExamAttempt attempt, ExamItemView item, List<ExamItemView> allItems) {
        attempt.setCurrentOrderIndex(item.orderIndex());
        attempt.setPlayCount(0);
        attempt.setLastPlayRequestId(null);
        attempt.setLastPlayAllowed(null);

        if (PartBudgets.isSharedClock(item.section())) {
            if (!item.section().equals(attempt.getActiveSection())) {
                // Just entered this part — its clock starts now. Moving between items already inside the same part
                // keeps the existing sectionStartedAt.
                attempt.setSectionStartedAt(clock.instant());
            }
            attempt.setActiveSection(item.section());
        } else {
            attempt.setActiveSection(null);
            attempt.setSectionStartedAt(null);
        }
    }

    /**
     * The prep/response seconds the CLIENT should actually count down from for
     * {@code item}. An own-clock item gets its static values. A shared-clock
     * item gets no prep and, as response, what is left of its part's clock.
     * Must be called AFTER {@link #startTask}, which sets the part's start.
     */
    public int resolveEffectivePrepSeconds(ExamItemView item) {
        return PartBudgets.isSharedClock(item.section()) ? 0 : item.prepSeconds();
    }

    public int resolveEffectiveResponseSeconds(ExamAttempt attempt, ExamItemView item, List<ExamItemView> allItems) {
        if (!PartBudgets.isSharedClock(item.section())) {
            return item.responseSeconds();
        }
        long budget = PartBudgets.sectionSeconds(attempt, item.section(), allItems);
        // sectionStartedAt is null when the student hasn't reached this part yet (getAllTasks prefetches items of
        // later parts): the whole part is still ahead.
        if (attempt.getSectionStartedAt() == null || !item.section().equals(attempt.getActiveSection())) {
            return (int) budget;
        }
        long elapsedSeconds = Duration.between(attempt.getSectionStartedAt(), clock.instant()).getSeconds();
        return (int) Math.max(0, budget - elapsedSeconds);
    }
}
