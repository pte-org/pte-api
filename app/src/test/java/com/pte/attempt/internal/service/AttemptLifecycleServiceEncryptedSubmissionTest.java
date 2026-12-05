package com.pte.attempt.internal.service;

import com.pte.attempt.internal.service.capability.CapabilityNegotiationService;
import com.pte.attempt.internal.config.EncryptionKeyProvider;
import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.exception.answer.AnswerIntegrityLevelMismatchException;
import com.pte.attempt.internal.dto.request.EncryptedSubmissionRequest;
import com.pte.attempt.internal.dto.request.SubmitAnswerRequest;
import com.pte.attempt.internal.dto.response.AttemptTaskResponse;
import com.pte.attempt.internal.mapper.AttemptMapper;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.attempt.internal.service.cache.ExamItemView;
import com.pte.session.SessionService;
import com.pte.shared.security.CurrentUser;
import com.pte.attempt.internal.service.deadline.AttemptSaveDeadlineGuard;
import com.pte.attempt.internal.service.deadline.TimerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.security.PrivateKey;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Ported from services/exam-delivery's own AttemptServicePhase2Test — same
 * coverage, new package. Covers conditional submission routing:
 * submitAnswer rejects STRICT-pinned attempts, submitEncryptedAnswer rejects
 * STANDARD-pinned attempts, and a valid encrypted submission on a
 * STRICT-pinned attempt decrypts and processes via EncryptionKeyProvider's
 * private key.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AttemptLifecycleService (encrypted submissions)")
class AttemptLifecycleServiceEncryptedSubmissionTest {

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
    private UUID tenantId;
    private CurrentUser caller;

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
        tenantId = UUID.randomUUID();
        caller = new CurrentUser(studentPublicId, tenantId, List.of("student"));
    }

    @Test
    @DisplayName("submitAnswer on STRICT-pinned attempt throws AnswerIntegrityLevelMismatchException")
    void submitAnswerOnStrictPinnedAttemptThrows() {
        UUID attemptPublicId = UUID.randomUUID();
        UUID pinnedItemPublicId = UUID.randomUUID();
        ExamAttempt attempt = createInProgressAttempt(attemptPublicId, "STRICT");

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));

        SubmitAnswerRequest request = new SubmitAnswerRequest(pinnedItemPublicId, "2");

        assertThatThrownBy(() -> attemptLifecycleService.submitAnswer(attemptPublicId, request, caller))
            .isInstanceOf(AnswerIntegrityLevelMismatchException.class);
    }

    @Test
    @DisplayName("submitEncryptedAnswer on STANDARD-pinned attempt throws AnswerIntegrityLevelMismatchException")
    void submitEncryptedAnswerOnStandardPinnedAttemptThrows() {
        UUID attemptPublicId = UUID.randomUUID();
        UUID pinnedItemPublicId = UUID.randomUUID();
        ExamAttempt attempt = createInProgressAttempt(attemptPublicId, "STANDARD");

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));

        EncryptedSubmissionRequest request = new EncryptedSubmissionRequest(
            pinnedItemPublicId, "wrappedKeyBase64", "ivBase64", "ciphertextBase64");

        assertThatThrownBy(() -> attemptLifecycleService.submitEncryptedAnswer(attemptPublicId, request, caller))
            .isInstanceOf(AnswerIntegrityLevelMismatchException.class);
    }

    @Test
    @DisplayName("submitEncryptedAnswer on STRICT-pinned attempt with valid encrypted payload decrypts and completes")
    void submitEncryptedAnswerOnStrictPinnedAttemptSucceeds() {
        UUID attemptPublicId = UUID.randomUUID();
        UUID pinnedItemPublicId = UUID.randomUUID();
        String decryptedPlaintext = "2";

        ExamAttempt attempt = createInProgressAttempt(attemptPublicId, "STRICT");
        ExamItemView item = createItem(pinnedItemPublicId);
        PrivateKey privateKey = mock(PrivateKey.class);

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));
        when(attemptRepository.findWithLockById(attempt.getId())).thenReturn(Optional.of(attempt));
        when(encryptionKeyProvider.getPrivateKey()).thenReturn(privateKey);

        EncryptedSubmissionRequest request = new EncryptedSubmissionRequest(
            pinnedItemPublicId, "wrappedKeyBase64", "ivBase64", "ciphertextBase64");
        when(submissionDecryptionService.decrypt(eq(request), eq(privateKey))).thenReturn(decryptedPlaintext);

        // Only one item -> nextIndex >= total -> attempt completes.
        when(attemptRepository.save(any(ExamAttempt.class))).thenReturn(attempt);

        AttemptTaskResponse response = attemptLifecycleService.submitEncryptedAnswer(attemptPublicId, request, caller);

        assertThat(response.attemptPublicId()).isEqualTo(attemptPublicId);
        assertThat(response.completed()).isTrue();
        assertThat(response.encryptionPublicKey()).isNull();
        verify(answerSubmitService).submit(attempt, item, decryptedPlaintext);
    }

    @Test
    @DisplayName("submitEncryptedAnswer decrypts using the private key from EncryptionKeyProvider")
    void submitEncryptedAnswerUsesPrivateKeyFromProvider() {
        UUID attemptPublicId = UUID.randomUUID();
        UUID pinnedItemPublicId = UUID.randomUUID();

        ExamAttempt attempt = createInProgressAttempt(attemptPublicId, "STRICT");
        ExamItemView item = createItem(pinnedItemPublicId);
        PrivateKey privateKey = mock(PrivateKey.class);

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
            .thenReturn(Optional.of(attempt));
        when(attemptRepository.findWithLockById(attempt.getId())).thenReturn(Optional.of(attempt));
        when(encryptionKeyProvider.getPrivateKey()).thenReturn(privateKey);
        when(attemptRepository.save(any(ExamAttempt.class))).thenReturn(attempt);

        EncryptedSubmissionRequest request = new EncryptedSubmissionRequest(
            pinnedItemPublicId, "wrappedKeyBase64", "ivBase64", "ciphertextBase64");
        when(submissionDecryptionService.decrypt(eq(request), eq(privateKey))).thenReturn("answer");

        attemptLifecycleService.submitEncryptedAnswer(attemptPublicId, request, caller);

        verify(submissionDecryptionService).decrypt(request, privateKey);
    }

    private ExamAttempt createInProgressAttempt(UUID publicId, String answerIntegrityLevel) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(1L);
        attempt.setPublicId(publicId);
        attempt.setStudentPublicId(studentPublicId);
        attempt.setTenantId(tenantId);
        attempt.begin(com.pte.TestClocks.fixed().instant());
        attempt.setCurrentOrderIndex(0);

        attempt.setAnswerIntegrityLevel(answerIntegrityLevel);
        return attempt;
    }

    private ExamItemView createItem(UUID publicId) {
        return exam.add(FakeExam.withId(FakeExam.view(0, "READING", "MC_READING_SINGLE", 30, 60), publicId));
    }
}
