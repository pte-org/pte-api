package com.pte.itembank.internal.service.lifecycle;

import com.pte.itembank.domain.enums.QuestionStatus;
import com.pte.itembank.dto.request.BulkQuestionRequest;
import com.pte.itembank.dto.response.BulkQuestionResult;
import com.pte.itembank.internal.constant.ItembankConstants;
import com.pte.itembank.internal.exception.InvalidQuestionStatusTransitionException;
import com.pte.itembank.internal.exception.QuestionValidationException;
import com.pte.itembank.internal.repository.QuestionRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuestionBulkStatusServiceTest {

    private static final CurrentUser STAFF = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
    private static final CurrentUser MANAGER = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));

    private final QuestionLifecycleService lifecycle = mock(QuestionLifecycleService.class);
    private final QuestionRepository questions = mock(QuestionRepository.class);
    private final QuestionBulkStatusService service = new QuestionBulkStatusService(lifecycle, questions);

    @Test
    void submitsEachPickedDraftAndReportsTheRefusedOnesWithoutStopping() {
        UUID ok = UUID.randomUUID();
        UUID notDraft = UUID.randomUUID();
        UUID notMine = UUID.randomUUID();
        doThrow(new InvalidQuestionStatusTransitionException()).when(lifecycle).submitApproval(notDraft, STAFF);
        doThrow(new AccessDeniedException("denied")).when(lifecycle).submitApproval(notMine, STAFF);

        BulkQuestionResult result = service.submitForApproval(
                new BulkQuestionRequest(List.of(ok, notDraft, notMine, ok), false), STAFF);

        assertThat(result.done()).isEqualTo(1);
        assertThat(result.skipped()).extracting(BulkQuestionResult.Skipped::publicId).containsExactly(notDraft, notMine);
        assertThat(result.skipped().get(1).reason()).isEqualTo("denied");
        assertThat(result.remaining()).isZero();
        verify(lifecycle, times(1)).submitApproval(ok, STAFF);
    }

    @Test
    void submittingAllReadsOnlyTheCallersOwnDraftsUpToTheCapAndCountsTheRest() {
        when(questions.findDraftPublicIdsOf(eq(STAFF.userId()), eq(true), any(Pageable.class)))
                .thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
        // Counted after the run: the two just submitted are no longer drafts; 3 of the caller's drafts were past the cap.
        when(questions.countDraftsOf(STAFF.userId(), true)).thenReturn(3L);

        BulkQuestionResult result = service.submitForApproval(new BulkQuestionRequest(null, true), STAFF);

        assertThat(result.done()).isEqualTo(2);
        assertThat(result.remaining()).isEqualTo(3);
        verify(questions, never()).findPublicIdsByStatus(any(), any(Pageable.class));
    }

    @Test
    void theAdminSubmittingAllSendsOnlyTheirOwnDrafts() {
        CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
        when(questions.findDraftPublicIdsOf(eq(admin.userId()), eq(false), any(Pageable.class))).thenReturn(List.of());

        service.submitForApproval(new BulkQuestionRequest(null, true), admin);

        verify(questions).findDraftPublicIdsOf(eq(admin.userId()), eq(false), any(Pageable.class));
    }

    @Test
    void aManagerSubmittingAllLeavesOwnerlessDraftsToAcademicStaff() {
        when(questions.findDraftPublicIdsOf(eq(MANAGER.userId()), eq(false), any(Pageable.class))).thenReturn(List.of());

        service.submitForApproval(new BulkQuestionRequest(null, true), MANAGER);

        verify(questions).findDraftPublicIdsOf(eq(MANAGER.userId()), eq(false), any(Pageable.class));
    }

    @Test
    void approvingAllReadsTheQueueAndSkipsTheApproversOwnQuestions() {
        UUID theirs = UUID.randomUUID();
        UUID own = UUID.randomUUID();
        when(questions.findPublicIdsByStatus(eq(QuestionStatus.PENDING_APPROVAL), any(Pageable.class)))
                .thenReturn(List.of(theirs, own));
        doThrow(new AccessDeniedException("own question")).when(lifecycle).approve(own, MANAGER);
        when(questions.countByDeletedFalseAndStatus(QuestionStatus.PENDING_APPROVAL)).thenReturn(1L);

        BulkQuestionResult result = service.approve(new BulkQuestionRequest(null, true), MANAGER);

        assertThat(result.done()).isEqualTo(1);
        assertThat(result.skipped()).extracting(BulkQuestionResult.Skipped::publicId).containsExactly(own);
        // The one left waiting is the refused one, not a question past the cap.
        assertThat(result.remaining()).isZero();
        verify(lifecycle).approve(theirs, MANAGER);
    }

    @Test
    void anEmptyListNeverMeansEveryQuestion() {
        assertThatThrownBy(() -> service.approve(new BulkQuestionRequest(List.of(), false), MANAGER))
                .isInstanceOf(QuestionValidationException.class)
                .hasMessageContaining(ItembankConstants.BULK_TARGET_REQUIRED);
        verify(lifecycle, never()).approve(any(), any());
    }
}
