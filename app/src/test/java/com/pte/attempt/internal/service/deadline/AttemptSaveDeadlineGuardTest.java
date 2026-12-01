package com.pte.attempt.internal.service.deadline;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.dto.event.AttemptLateSyncRejectedEvent;
import com.pte.attempt.internal.exception.AttemptDeadlinePassedException;
import com.pte.billing.BillingSettingsService;
import com.pte.shared.exception.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * FR-01: {@code answers/save} (plain and encrypted) is refused with 409 {@code ATTEMPT_DEADLINE_PASSED} once the
 * attempt is past {@code examEndTime + grace}; the rejection publishes {@link AttemptLateSyncRejectedEvent}
 * (proctoring records the {@code LATE_SYNC_REJECTED} incident, once per attempt). {@code submit} never calls this guard.
 *
 * <p>Implementation note: the exception rolls the save transaction back, so the incident must be recorded in its own
 * transaction (REQUIRES_NEW listener) or the throwing method must declare {@code noRollbackFor}.
 */
@ExtendWith(MockitoExtension.class)
class AttemptSaveDeadlineGuardTest {

    private static final Instant END = Instant.parse("2026-11-28T10:00:00Z");

    @Mock
    private BillingSettingsService settings;
    @Mock
    private ApplicationEventPublisher events;

    private final UUID attemptId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();

    @BeforeEach
    void defaultGrace() {
        lenient().when(settings.examAnswerGraceSeconds(120)).thenReturn(120);
    }

    private AttemptSaveDeadlineGuard guardAt(Instant now) {
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        return new AttemptSaveDeadlineGuard(new AttemptDeadlinePolicy(settings, clock), events, clock);
    }

    private ExamAttempt attempt(Instant end) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setPublicId(attemptId);
        attempt.setSessionPublicId(sessionId);
        attempt.setTenantId(tenantId);
        attempt.setStudentPublicId(studentId);
        attempt.setExamEndTime(end);
        return attempt;
    }

    @Test
    void aSaveInsideTheExamIsAllowedAndPublishesNothing() {
        assertThatCode(() -> guardAt(END.minusSeconds(30)).requireWithinDeadline(attempt(END)))
                .doesNotThrowAnyException();

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aSaveInsideTheGraceIsAllowedIncludingTheExactBoundary() {
        assertThatCode(() -> guardAt(END.plusSeconds(120)).requireWithinDeadline(attempt(END)))
                .doesNotThrowAnyException();

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aSaveAfterTheGraceIsRejectedWith409AndTheDeadlineCode() {
        assertThatThrownBy(() -> guardAt(END.plusSeconds(121)).requireWithinDeadline(attempt(END)))
                .isInstanceOf(AttemptDeadlinePassedException.class)
                .isInstanceOf(DomainException.class)
                .satisfies(error -> {
                    DomainException domain = (DomainException) error;
                    assertThat(domain.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domain.getCode()).isEqualTo("ATTEMPT_DEADLINE_PASSED");
                });
    }

    @Test
    void aRejectedSavePublishesTheLateSyncEventForTheAttempt() {
        Instant now = END.plusSeconds(300);

        assertThatThrownBy(() -> guardAt(now).requireWithinDeadline(attempt(END)))
                .isInstanceOf(AttemptDeadlinePassedException.class);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(
                new AttemptLateSyncRejectedEvent(attemptId, sessionId, tenantId, studentId, now));
    }

    @Test
    void anAttemptWithoutAnEndTimeIsNeverRejected() {
        assertThatCode(() -> guardAt(END.plusSeconds(86_400)).requireWithinDeadline(attempt(null)))
                .doesNotThrowAnyException();

        verify(events, never()).publishEvent(any(Object.class));
    }
}
