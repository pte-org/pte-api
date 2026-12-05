package com.pte.attempt.internal.service;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.internal.config.EncryptionKeyProvider;
import com.pte.attempt.internal.dto.request.SubmitAnswerRequest;
import com.pte.attempt.internal.dto.response.AttemptTaskResponse;
import com.pte.attempt.internal.mapper.AttemptMapper;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.attempt.internal.service.capability.CapabilityNegotiationService;
import com.pte.session.SessionService;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import com.pte.attempt.internal.service.deadline.AttemptSaveDeadlineGuard;
import com.pte.attempt.internal.service.deadline.TimerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-01 end to end through {@link AttemptLifecycleService}: an attempt an hour past its {@code examEndTime} (far
 * beyond any grace) refuses {@code answers/save} and {@code answers} with 409 {@code ATTEMPT_DEADLINE_PASSED} before
 * anything is persisted, while {@code submit} still finalizes it with the answers already on the server.
 *
 * <p>The service constructor gains the deadline guard when this is implemented; update the constructor call below
 * only (the clock stays {@code TestClocks.fixed()}). Not a weakening: the assertions do not change.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AttemptLifecycleService past the attempt deadline")
class AttemptLifecycleServiceDeadlineTest {

    @Mock
    private ExamAttemptRepository attemptRepository;
    private final FakeExam exam = new FakeExam();
    @Mock
    private TimerService timerService;
    @Mock
    private AnswerSubmitService answerSubmitService;
    @Mock
    private EncryptionKeyProvider encryptionKeyProvider;
    @Mock
    private SubmissionDecryptionService submissionDecryptionService;
    @Mock
    private HeartbeatService heartbeatService;
    @Mock
    private CapabilityNegotiationService capabilityNegotiationService;
    @Mock
    private SessionService sessionService;
    @Mock
    private com.pte.billing.BillingSettingsService billingSettings;
    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    private AttemptLifecycleService service;
    private CurrentUser caller;
    private UUID attemptPublicId;
    private UUID itemId;
    private ExamAttempt attempt;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(billingSettings.examAnswerGraceSeconds(org.mockito.ArgumentMatchers.anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        AttemptSaveDeadlineGuard deadlineGuard = new AttemptSaveDeadlineGuard(
                new com.pte.attempt.internal.service.deadline.AttemptDeadlinePolicy(billingSettings,
                        com.pte.TestClocks.fixed()),
                eventPublisher, com.pte.TestClocks.fixed());
        service = new AttemptLifecycleService(attemptRepository, exam.contentService, timerService,
                answerSubmitService, new AttemptMapper(JsonMapper.builder().build()), encryptionKeyProvider,
                submissionDecryptionService, heartbeatService, capabilityNegotiationService, sessionService,
                deadlineGuard, com.pte.TestClocks.fixed());

        UUID studentId = UUID.randomUUID();
        caller = new CurrentUser(studentId, UUID.randomUUID(), List.of("student"));
        attemptPublicId = UUID.randomUUID();
        itemId = UUID.randomUUID();

        attempt = new ExamAttempt();
        attempt.setId(1L);
        attempt.setPublicId(attemptPublicId);
        attempt.setSessionPublicId(UUID.randomUUID());
        attempt.setStudentPublicId(studentId);
        attempt.setTenantId(caller.tenantId());
        attempt.setAnswerIntegrityLevel("STANDARD");
        attempt.begin(com.pte.TestClocks.fixed().instant().minusSeconds(7200));
        attempt.setExamEndTime(com.pte.TestClocks.fixed().instant().minusSeconds(3600));
        attempt.setCurrentOrderIndex(0);

        exam.add(FakeExam.withId(FakeExam.view(0, "WRITING", "WRITE_ESSAY", 0, 60), itemId));
        exam.add(1, "WRITING");

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentId))
                .thenReturn(Optional.of(attempt));
        when(attemptRepository.findWithLockById(1L)).thenReturn(Optional.of(attempt));
        when(attemptRepository.findStatusById(1L)).thenReturn(Optional.of(AttemptStatus.IN_PROGRESS));
        when(attemptRepository.save(any(ExamAttempt.class))).thenReturn(attempt);
    }

    @Test
    @DisplayName("answers/save after examEndTime + grace is rejected with 409 ATTEMPT_DEADLINE_PASSED and persists nothing")
    void saveAfterTheDeadlineIsRejected() {
        assertThatThrownBy(() -> service.saveAnswer(attemptPublicId, new SubmitAnswerRequest(itemId, "late"), caller))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> {
                    DomainException domain = (DomainException) error;
                    assertThat(domain.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domain.getCode()).isEqualTo("ATTEMPT_DEADLINE_PASSED");
                });

        verify(answerSubmitService, never()).submit(any(), any(), any());
        verify(answerSubmitService, never()).submit(any(), any(), any(), any());
    }

    @Test
    @DisplayName("an advancing answer after the deadline is rejected the same way")
    void advancingAnswerAfterTheDeadlineIsRejected() {
        assertThatThrownBy(() -> service.submitAnswer(attemptPublicId, new SubmitAnswerRequest(itemId, "late"), caller))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode())
                        .isEqualTo("ATTEMPT_DEADLINE_PASSED"));

        verify(answerSubmitService, never()).submit(any(), any(), any());
    }

    @Test
    @DisplayName("submit after the deadline still finalizes the attempt with the answers already on the server")
    void submitAfterTheDeadlineStillSucceeds() {
        AttemptTaskResponse response = service.submitAttempt(attemptPublicId, caller);

        assertThat(response.completed()).isTrue();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        verify(attemptRepository).save(attempt);
    }
}
