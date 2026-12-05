package com.pte.attempt.internal.service;

import com.pte.attempt.internal.service.capability.CapabilityNegotiationService;
import com.pte.attempt.internal.config.EncryptionKeyProvider;
import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.internal.dto.response.AttemptTaskResponse;
import com.pte.attempt.internal.mapper.AttemptMapper;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.attempt.internal.service.cache.ExamItemView;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Covers {@link AttemptLifecycleService#getAllTasks}: the bulk prefetch
 * endpoint returns all items in order, with correct section flags
 * ({@code canNavigatePrevious}/{@code canNavigateNext}) and correct
 * {@code prepSeconds}/{@code responseSeconds} per item.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AttemptLifecycleService.getAllTasks")
class AttemptLifecycleServiceGetAllTasksTest {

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

    private AttemptLifecycleService service;

    private UUID studentPublicId;
    private CurrentUser caller;
    private UUID attemptPublicId;
    private ExamAttempt attempt;

    @BeforeEach
    void setUp() {
        service = new AttemptLifecycleService(
                attemptRepository,
                exam.contentService,
                timerService,
                answerSubmitService,
                new AttemptMapper(JsonMapper.builder().build()),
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

        attempt = new ExamAttempt();
        attempt.setId(1L);
        attempt.setStudentPublicId(studentPublicId);
        attempt.setTenantId(caller.tenantId());
        attempt.begin(com.pte.TestClocks.fixed().instant());
        attempt.setCurrentOrderIndex(0);

        attempt.setAnswerIntegrityLevel("STANDARD");

        when(attemptRepository.findByPublicIdAndStudentPublicId(attemptPublicId, studentPublicId))
                .thenReturn(Optional.of(attempt));
    }

    private ExamItemView item(int orderIndex, String section, String taskType) {
        return exam.add(FakeExam.view(orderIndex, section, taskType, 0, 60));
    }

    @Test
    @DisplayName("returns all items in order for an OFFICIAL_EXAM attempt")
    void getAllTasks_officialExam_returnsAllItemsInOrder() {
        attempt.setExamMode("OFFICIAL_EXAM");
        ExamItemView item0 = item(0, "SPEAKING", "READ_ALOUD");
        ExamItemView item1 = item(1, "SPEAKING", "READ_ALOUD");
        ExamItemView item2 = item(2, "SPEAKING", "READ_ALOUD");

        ExamItemView view0 = item0;
        ExamItemView view1 = item1;
        ExamItemView view2 = item2;

        when(timerService.resolveEffectivePrepSeconds(view0)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view0, List.of(view0, view1, view2))).thenReturn(60);
        when(timerService.resolveEffectivePrepSeconds(view1)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view1, List.of(view0, view1, view2))).thenReturn(60);
        when(timerService.resolveEffectivePrepSeconds(view2)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view2, List.of(view0, view1, view2))).thenReturn(60);

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).task().orderIndex()).isEqualTo(0);
        assertThat(result.get(1).task().orderIndex()).isEqualTo(1);
        assertThat(result.get(2).task().orderIndex()).isEqualTo(2);
        assertThat(result.get(0).completed()).isFalse();
    }

    @Test
    @DisplayName("OFFICIAL_EXAM: navigation stays inside WRITING and never crosses back into SPEAKING")
    void getAllTasks_officialExam_navigationStopsAtSectionBoundary() {
        attempt.setExamMode("OFFICIAL_EXAM");
        ExamItemView item0 = item(0, "SPEAKING", "READ_ALOUD");
        ExamItemView item1 = item(1, "WRITING", "WRITE_ESSAY");
        ExamItemView item2 = item(2, "WRITING", "WRITE_ESSAY");

        ExamItemView view0 = item0;
        ExamItemView view1 = item1;
        ExamItemView view2 = item2;
        List<ExamItemView> allViews = List.of(view0, view1, view2);

        when(timerService.resolveEffectivePrepSeconds(view0)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view0, allViews)).thenReturn(60);
        when(timerService.resolveEffectivePrepSeconds(view1)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view1, allViews)).thenReturn(60);
        when(timerService.resolveEffectivePrepSeconds(view2)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view2, allViews)).thenReturn(60);

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        // SPEAKING item: no manual navigation at all
        assertThat(result.get(0).task().canNavigatePrevious()).isFalse();
        assertThat(result.get(0).task().canNavigateNext()).isFalse();
        // first WRITING item: previous would re-enter SPEAKING, next stays in WRITING
        assertThat(result.get(1).task().canNavigatePrevious()).isFalse();
        assertThat(result.get(1).task().canNavigateNext()).isTrue();
        // last item: has prev, canNavigateNext=true (pressing Next completes the attempt)
        assertThat(result.get(2).task().canNavigatePrevious()).isTrue();
        assertThat(result.get(2).task().canNavigateNext()).isTrue();
    }

    @Test
    @DisplayName("TEST mode SPEAKING: both nav flags false")
    void getAllTasks_testModeSpeaking_noNavigation() {
        attempt.setExamMode("TEST");
        ExamItemView item0 = item(0, "SPEAKING", "READ_ALOUD");
        ExamItemView item1 = item(1, "SPEAKING", "READ_ALOUD");

        ExamItemView view0 = item0;
        ExamItemView view1 = item1;
        List<ExamItemView> allViews = List.of(view0, view1);

        when(timerService.resolveEffectivePrepSeconds(view0)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view0, allViews)).thenReturn(40);
        when(timerService.resolveEffectivePrepSeconds(view1)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view1, allViews)).thenReturn(40);

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        assertThat(result.get(0).task().canNavigatePrevious()).isFalse();
        assertThat(result.get(0).task().canNavigateNext()).isFalse();
        assertThat(result.get(1).task().canNavigatePrevious()).isFalse();
        assertThat(result.get(1).task().canNavigateNext()).isFalse();
    }

    @Test
    @DisplayName("TEST mode READING: canNavigateNext within section, canNavigatePrevious false")
    void getAllTasks_testModeReading_navigationWithinSection() {
        attempt.setExamMode("TEST");
        ExamItemView item0 = item(0, "READING", "READING_AND_WRITING_FILL_IN_THE_BLANKS");
        ExamItemView item1 = item(1, "READING", "READING_AND_WRITING_FILL_IN_THE_BLANKS");
        ExamItemView item2 = item(2, "READING", "READING_AND_WRITING_FILL_IN_THE_BLANKS");

        ExamItemView view0 = item0;
        ExamItemView view1 = item1;
        ExamItemView view2 = item2;
        List<ExamItemView> allViews = List.of(view0, view1, view2);

        when(timerService.resolveEffectivePrepSeconds(view0)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view0, allViews)).thenReturn(600);
        when(timerService.resolveEffectivePrepSeconds(view1)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view1, allViews)).thenReturn(600);
        when(timerService.resolveEffectivePrepSeconds(view2)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view2, allViews)).thenReturn(600);

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        // first reading item: prev=false (index 0), next=true
        assertThat(result.get(0).task().canNavigatePrevious()).isFalse();
        assertThat(result.get(0).task().canNavigateNext()).isTrue();
        // middle: prev=true (adjacent reading item), next=true
        assertThat(result.get(1).task().canNavigatePrevious()).isTrue();
        assertThat(result.get(1).task().canNavigateNext()).isTrue();
        // last: prev=true, canNavigateNext=true (pressing Next completes the attempt)
        assertThat(result.get(2).task().canNavigatePrevious()).isTrue();
        assertThat(result.get(2).task().canNavigateNext()).isTrue();
    }

    @Test
    @DisplayName("completed attempt returns a single completed response, not a task list")
    void getAllTasks_completedAttempt_returnsCompletedResponse() {
        attempt.submit(com.pte.TestClocks.fixed().instant());

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).completed()).isTrue();
        assertThat(result.get(0).task()).isNull();
    }

    @Test
    @DisplayName("encryptionPublicKey is populated for STRICT attempts")
    void getAllTasks_strictPinned_encryptionKeyPopulated() {
        attempt.setExamMode("OFFICIAL_EXAM");
        attempt.setAnswerIntegrityLevel("STRICT");
        ExamItemView item0 = item(0, "SPEAKING", "READ_ALOUD");

        ExamItemView view0 = item0;
        when(timerService.resolveEffectivePrepSeconds(view0)).thenReturn(0);
        when(timerService.resolveEffectiveResponseSeconds(attempt, view0, List.of(view0))).thenReturn(60);
        when(encryptionKeyProvider.getPublicKeyBase64()).thenReturn("base64key==");

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        assertThat(result.get(0).encryptionPublicKey()).isEqualTo("base64key==");
    }

    @Test
    @DisplayName("totalTasks reflects the full list size, not just the current position")
    void getAllTasks_totalTasksIsFullListSize() {
        attempt.setExamMode("OFFICIAL_EXAM");
        for (int i = 0; i < 5; i++) {
            item(i, "SPEAKING", "READ_ALOUD");
        }
        attempt.setCurrentOrderIndex(2);  // student is mid-exam

        List<ExamItemView> allViews = List.copyOf(exam.items);
        for (ExamItemView v : allViews) {
            when(timerService.resolveEffectivePrepSeconds(v)).thenReturn(0);
            when(timerService.resolveEffectiveResponseSeconds(attempt, v, allViews)).thenReturn(60);
        }

        List<AttemptTaskResponse> result = service.getAllTasks(attemptPublicId, caller);

        assertThat(result).hasSize(5);
        result.forEach(r -> assertThat(r.task().totalTasks()).isEqualTo(5));
    }
}
