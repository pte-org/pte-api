package com.pte.attempt.domain;

import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.dto.event.AttemptSubmittedEvent;
import com.pte.shared.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.AfterDomainEventPublication;
import org.springframework.data.domain.DomainEvents;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The critical-path aggregate. It points at the single frozen exam of its session
 * ({@code examVersionPublicId}) and carries the session policy it started under; items are read from
 * that exam through a cache, not copied per attempt. The DB unique
 * constraint on (session, student) is the actual double-attempt guard, not
 * an app-level check; {@code @Version} guards concurrent writes to the same
 * attempt (e.g. a racing timer-expiry auto-submit and a manual submit).
 */
@Entity
@Table(name = "exam_attempts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_exam_attempt_session_student_number",
                columnNames = {"session_public_id", "student_public_id", "attempt_number"})
}, indexes = {
        @Index(name = "idx_attempts_tenant", columnList = "tenant_id"),
        @Index(name = "idx_attempts_student_status", columnList = "student_public_id, status")
})
@Getter
@Setter
@NoArgsConstructor
public class ExamAttempt extends BaseEntity {

    @Column(name = "session_public_id", nullable = false)
    private UUID sessionPublicId;

    @Column(name = "student_public_id", nullable = false)
    private UUID studentPublicId;

    /** 1-based immutable submission sequence for this student in the session. */
    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    /** Retry limit copied from the locked session when this immutable attempt is created. */
    @Column(name = "max_retries_per_student", nullable = false, columnDefinition = "integer not null default 0")
    private int maxRetriesPerStudent;

    @Column(nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttemptStatus status = AttemptStatus.CREATED;

    @Column
    private Instant startedAt;

    @Column
    private Instant submittedAt;

    /**
     * {@code startedAt} plus the sum of every item's own
     * {@code prepSeconds + responseSeconds} — the whole-attempt deadline shown
     * as a countdown in the client's app bar. Computed once, right after
     * {@link #begin()}, from the exam terms copied at start; never
     * recomputed afterward. The client is the only thing that ever acts on
     * this value — no server-side enforcement reads it.
     */
    @Column
    private Instant examEndTime;

    /**
     * Reading and Listening part times copied from the template when the attempt starts, so a later template edit
     * never moves a running attempt. Null for exams whose template set none: the part then sums its items' times.
     */
    @Column(name = "reading_budget_seconds")
    private Integer readingBudgetSeconds;

    @Column(name = "listening_budget_seconds")
    private Integer listeningBudgetSeconds;

    /** Audit fact only — set once at creation from the accepted {@code deviceCheckConfirmed} flag, never re-checked. */
    @Column
    private Instant deviceCheckPassedAt;

    /** Current item pointer — "which task is current" lives here, independent of any per-task timing state. */
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int currentOrderIndex;

    /** Task-local audio-replay counter, reset to 0 whenever {@link com.pte.attempt.internal.service.deadline.TimerService#startTask} starts a (new or resumed) task. */
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int playCount;

    /**
     * Idempotency for the audio-play endpoint, scoped to the current task only
     * (reset alongside {@link #playCount}). A repeated request with the same
     * key replays {@link #lastPlayAllowed} instead of incrementing again.
     */
    @Column
    private String lastPlayRequestId;

    @Column
    private Boolean lastPlayAllowed;

    /**
     * Section-scoped shared-budget tracking:
     * {@link com.pte.attempt.internal.service.deadline.TimerService#resolveEffectiveResponseSeconds}
     * uses these to compute how much of a section's shared time budget (currently only
     * READING) remains, so the client can keep receiving a correct, live "remaining seconds"
     * value in {@code TaskView.responseSeconds} purely from a per-task-fetch response —
     * without the client ever needing an absolute deadline timestamp or a repeated poll to
     * stay in sync, and without the client ever seeing more than one task at a time. Null
     * for a task-scoped section (the common case).
     */
    @Column
    private String activeSection;

    @Column
    private Instant sectionStartedAt;

    /** Canonical, allowlisted capability set accepted when this attempt started. */
    @Column(name = "capability_fingerprint", length = 2048)
    private String capabilityFingerprint;

    /** The single frozen exam this attempt sits; items are read from it, never copied per attempt. */
    @Column(name = "exam_version_public_id", nullable = false)
    private UUID examVersionPublicId;

    /** Definition the exam was built from (timing, weights); copied from the exam version at start. */
    @Column(name = "exam_definition_public_id", nullable = false)
    private UUID examDefinitionPublicId;

    @Column(name = "exam_definition_version")
    private Integer examDefinitionVersion;

    /** Session policy as it stood when the attempt started; never re-read for the attempt's lifetime. */
    @Column(name = "replay_policy_type", nullable = false)
    private String replayPolicyType = "UNLIMITED";

    @Column(name = "replay_policy_limit")
    private Integer replayPolicyLimit;

    @Column(name = "device_check_required", nullable = false)
    private boolean deviceCheckRequired;

    @Column(name = "proctor_required", nullable = false)
    private boolean proctorRequired;

    @Column(name = "answer_integrity_level", nullable = false)
    private String answerIntegrityLevel = "STANDARD";

    @Column(name = "exam_mode", nullable = false, length = 16)
    private String examMode = "OFFICIAL_EXAM";

    @Column(name = "lockdown_mode", length = 20)
    private String lockdownMode;

    /**
     * Last heartbeat. Written with a targeted update that bypasses {@code @Version}, so the ~15s
     * presence signal never contends with the answer and replay writes that lock this row.
     */
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    /**
     * Set when the host freezes the session grading and leaves this attempt out (never submitted, withdrawn...).
     * Written with a targeted UPDATE so the optimistic version and the grading preview version stay unchanged.
     */
    @Column(name = "grading_excluded", nullable = false)
    private boolean gradingExcluded;

    @Column(name = "grading_exclusion_reason", length = 500)
    private String gradingExclusionReason;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<AttemptAnswer> answers = new ArrayList<>();

    @Version
    private Long version;

    /** Events registered by state changes; the repository publishes them when this attempt is saved. */
    @Transient
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private final List<Object> domainEvents = new ArrayList<>();

    public void begin(Instant now) {
        this.status = AttemptStatus.IN_PROGRESS;
        this.startedAt = now;
    }

    public void submit(Instant now) {
        this.status = AttemptStatus.SUBMITTED;
        this.submittedAt = now;
        domainEvents.add(new AttemptSubmittedEvent(getPublicId(), sessionPublicId, getTenantId()));
    }

    @DomainEvents
    Collection<Object> domainEvents() {
        return List.copyOf(domainEvents);
    }

    @AfterDomainEventPublication
    void clearDomainEvents() {
        domainEvents.clear();
    }

    public boolean isInProgress() {
        return status == AttemptStatus.IN_PROGRESS;
    }
}
