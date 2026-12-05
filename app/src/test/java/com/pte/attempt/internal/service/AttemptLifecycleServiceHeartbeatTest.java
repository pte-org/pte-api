package com.pte.attempt.internal.service;

import com.pte.attempt.internal.service.capability.CapabilityNegotiationService;
import com.pte.attempt.internal.config.EncryptionKeyProvider;
import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.exception.AttemptAlreadyCompleteException;
import com.pte.attempt.internal.exception.AttemptNotFoundException;
import com.pte.attempt.internal.mapper.AttemptMapper;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.session.SessionService;
import com.pte.shared.security.CurrentUser;
import com.pte.attempt.internal.service.deadline.AttemptSaveDeadlineGuard;
import com.pte.attempt.internal.service.deadline.TimerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Ported from services/exam-delivery's own AttemptServiceHeartbeatTest —
 * same coverage, new package. Confirms {@code recordHeartbeat} uses the
 * lightweight {@code findByPublicIdAndStudentPublicId} lookup, not the
 * heavier pinned-snapshot-eager-fetching one.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AttemptLifecycleService.recordHeartbeat")
class AttemptLifecycleServiceHeartbeatTest {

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
    private AttemptSaveDeadlineGuard deadlineGuard;

    private AttemptLifecycleService attemptLifecycleService;
    private UUID studentPublicId;
    private CurrentUser caller;
    private UUID attemptPublicId;

    @BeforeEach
    void setUp() {
        AttemptMapper attemptMapper = new AttemptMapper(JsonMapper.builder().build());
        attemptLifecycleService = new AttemptLifecycleService(
                attemptRepository,
                exam.contentService,
                timerService,
                answerSubmitService,
                attemptMapper,
                encryptionKeyProvider,
                submissionDecryptionService,
                heartbeatService,
                capabilityNegotiationService,
                sessionService,
                deadlineGuard,
                com.pte.TestClocks.fixed());

        studentPublicId = UUID.randomUUID();
        caller = new CurrentUser(studentPublicId, UUID.randomUUID(), List.of("student"));
        attemptPublicId = UUID.randomUUID();
    }

    @Test
    @DisplayName("owning student on an IN_PROGRESS attempt records a heartbeat")
    void recordHeartbeat_owningStudentInProgress_succeeds() {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(1L);
        attempt.setStudentPublicId(studentPublicId);
        attempt.setTenantId(caller.tenantId());
        attempt.begin(com.pte.TestClocks.fixed().instant());
        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));

        attemptLifecycleService.recordHeartbeat(attemptPublicId, caller);

        verify(heartbeatService).recordHeartbeat(attempt);
    }

    @Test
    @DisplayName("a non-owner (or nonexistent attempt) throws AttemptNotFoundException, never records")
    void recordHeartbeat_notOwned_throwsWithoutRecording() {
        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptLifecycleService.recordHeartbeat(attemptPublicId, caller))
            .isInstanceOf(AttemptNotFoundException.class);

        verify(heartbeatService, never()).recordHeartbeat(any());
    }

    @Test
    @DisplayName("a non-IN_PROGRESS attempt throws AttemptAlreadyCompleteException, never records")
    void recordHeartbeat_notInProgress_throwsWithoutRecording() {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(1L);
        attempt.setStudentPublicId(studentPublicId);
        attempt.setTenantId(caller.tenantId());
        attempt.begin(com.pte.TestClocks.fixed().instant());
        attempt.submit(com.pte.TestClocks.fixed().instant());
        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> attemptLifecycleService.recordHeartbeat(attemptPublicId, caller))
            .isInstanceOf(AttemptAlreadyCompleteException.class);

        verify(heartbeatService, never()).recordHeartbeat(any());
    }
}
