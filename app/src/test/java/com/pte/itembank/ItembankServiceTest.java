package com.pte.itembank;

import com.pte.itembank.domain.Question;
import com.pte.itembank.domain.QuestionOption;
import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.domain.enums.QuestionPool;
import com.pte.itembank.domain.enums.QuestionStatus;
import com.pte.itembank.dto.request.CreateQuestionRequest;
import com.pte.itembank.dto.request.UpdateQuestionRequest;
import com.pte.itembank.dto.response.QuestionFreezeView;
import com.pte.itembank.dto.response.QuestionResponse;
import com.pte.itembank.dto.response.QuestionStatsResponse;
import com.pte.itembank.internal.exception.InvalidQuestionStatusTransitionException;
import com.pte.itembank.internal.exception.QuestionNotFoundException;
import com.pte.itembank.internal.exception.QuestionValidationException;
import com.pte.itembank.internal.repository.QuestionRepository;
import com.pte.itembank.internal.repository.TaskTypeCountProjection;
import com.pte.itembank.internal.service.ItembankAccessPolicy;
import com.pte.itembank.internal.service.QuestionValidationHelper;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.web.PagedResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Covers the {@code itembank → assessment} boundary contract (Phase 05/A):
 * {@code create}/{@code get}/{@code listAccessible} preserve the platform-bank
 * rules, and {@code freeze} — the only way {@code assessment} is
 * allowed to read question content — returns options already in delivery
 * order (rotated for {@code RE_ORDER_PARAGRAPHS}, ported from services/authoring's
 * own {@code SnapshotPublishServiceTest.deliveryOrder} coverage).
 */
@ExtendWith(MockitoExtension.class)
class ItembankServiceTest {

    private static final UUID TENANT_ID = UUID.randomUUID();

    @Mock
    private QuestionRepository questionRepository;

    private ItembankService service;
    private CurrentUser hostCaller;
    private CurrentUser platformCaller;
    private CurrentUser platformAdminCaller;

    @BeforeEach
    void setUp() {
        service = com.pte.itembank.ItembankFixtures.itembankService(questionRepository, new QuestionValidationHelper(null),
                new ItembankAccessPolicy());
        hostCaller = new CurrentUser(UUID.randomUUID(), TENANT_ID, List.of("HOST_ADMIN"));
        platformCaller = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_AUTHOR"));
        platformAdminCaller = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    }

    private Question questionWithOptions(PteTaskType taskType, UUID tenantId, int optionCount) {
        Question question = new Question();
        question.setPteTaskType(taskType);
        question.setTenantId(tenantId);
        question.setStatus(QuestionStatus.APPROVED);
        for (int i = 0; i < optionCount; i++) {
            QuestionOption option = new QuestionOption();
            option.setText("option-" + i);
            option.setOrderIndex(i);
            option.setCorrect(false);
            question.addOption(option);
        }
        return question;
    }

    // ------------------------------------------------------------------
    // create — platform-only question-bank write enforcement
    // ------------------------------------------------------------------

    @Test
    void create_sharedByHostCaller_throwsForbidden() {
        CreateQuestionRequest request = new CreateQuestionRequest(
                "READ_ALOUD", "prompt", null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.create(request, hostCaller)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void create_sharedByPlatformCallerPersistsApprovedPlatformQuestion() {
        when(questionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        CreateQuestionRequest request = new CreateQuestionRequest(
                "READ_ALOUD", "prompt", null, null, null, null, null, null, null);

        QuestionResponse response = service.create(request, platformCaller);

        assertThat(response.tenantId()).isNull();
    }

    // ------------------------------------------------------------------
    // get — accessibility gate reused by assessment.BlueprintService
    // ------------------------------------------------------------------

    @Test
    void get_question_readableByAnyTenant() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionResponse response = service.get(publicId, hostCaller);

        assertThat(response).isNotNull();
    }

    @Test
    void get_unknownQuestion_throwsNotFound() {
        UUID publicId = UUID.randomUUID();
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(publicId, hostCaller)).isInstanceOf(QuestionNotFoundException.class);
    }

    @Test
    void listAccessiblePage_appliesFiltersAndPreservesCommonPageMetadata() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setPublicId(publicId);
        question.setTaskTypeKey("READ_ALOUD");
        question.setTaskTypeSection("SPEAKING");
        PageRequest pageable = PageRequest.of(1, 1);
        when(questionRepository.findPagePublicIdsByAiGenerated(eq("READ_ALOUD"), eq("SPEAKING"),
                eq(QuestionStatus.APPROVED), isNull(QuestionPool.class), eq("read"), isNull(UUID.class),
                isNull(CefrLevel.class), isNull(Boolean.class), any(), anyBoolean(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicId), pageable, 3));
        when(questionRepository.findWithOptionsByPublicIdIn(List.of(publicId))).thenReturn(List.of(question));

        PagedResult<QuestionResponse> result = service.listAccessible(
                platformCaller, 1, 1, "READ_ALOUD", "SPEAKING", "APPROVED", " read ");

        assertThat(result.data()).extracting(QuestionResponse::publicId).containsExactly(publicId);
        assertThat(result.meta().page()).isEqualTo(1);
        assertThat(result.meta().size()).isEqualTo(1);
        assertThat(result.meta().totalElements()).isEqualTo(3);
        assertThat(result.meta().totalPages()).isEqualTo(3);
        assertThat(result.meta().hasNext()).isTrue();
        assertThat(result.meta().hasPrevious()).isTrue();
    }

    @Test
    void stats_returnsSectionAndDraftCounts() {
        when(questionRepository.countByDeletedFalse()).thenReturn(12L);
        when(questionRepository.countBySection()).thenReturn(List.<Object[]>of(
                new Object[] { "LISTENING", 2L },
                new Object[] { "READING", 3L },
                new Object[] { "WRITING", 4L },
                new Object[] { "SPEAKING", 3L }));
        when(questionRepository.countByStatus()).thenReturn(List.<Object[]>of(
                new Object[] { QuestionStatus.DRAFT, 5L }));

        QuestionStatsResponse stats = service.stats(platformCaller);

        assertThat(stats.total()).isEqualTo(12L);
        assertThat(stats.listening()).isEqualTo(2L);
        assertThat(stats.reading()).isEqualTo(3L);
        assertThat(stats.writing()).isEqualTo(4L);
        assertThat(stats.speaking()).isEqualTo(3L);
        assertThat(stats.draft()).isEqualTo(5L);
    }

    // ------------------------------------------------------------------
    // freeze — the only content-read path assessment is allowed to use
    // ------------------------------------------------------------------

    @Test
    void freeze_unknownQuestion_throwsNotFound() {
        UUID publicId = UUID.randomUUID();
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.freeze(publicId)).isInstanceOf(QuestionNotFoundException.class);
    }

    @Test
    void freeze_draftQuestionIsNotAvailableForGeneration() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.DRAFT);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.freeze(publicId)).isInstanceOf(QuestionNotFoundException.class);
    }

    @Test
    void freeze_copiesAllScalarFieldsAndOptionMetadata() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.MC_READING_SINGLE, null, 0);
        question.setPromptText("Passage");
        question.setReferenceAnswerText("ref");
        question.setCorrectAnswerText("correct");
        question.setMinWordCount(10);
        question.setMaxWordCount(20);
        QuestionOption option = new QuestionOption();
        option.setText("A");
        option.setOrderIndex(0);
        option.setCorrect(true);
        option.setBlankIndex(2);
        option.setCorrectGapIndex(1);
        question.addOption(option);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionFreezeView view = service.freeze(publicId);

        assertThat(view.pteTaskType()).isEqualTo(PteTaskType.MC_READING_SINGLE);
        assertThat(view.promptText()).isEqualTo("Passage");
        assertThat(view.referenceAnswerText()).isEqualTo("ref");
        assertThat(view.correctAnswerText()).isEqualTo("correct");
        assertThat(view.minWordCount()).isEqualTo(10);
        assertThat(view.maxWordCount()).isEqualTo(20);
        assertThat(view.options()).hasSize(1);
        QuestionFreezeView.Option frozenOption = view.options().get(0);
        assertThat(frozenOption.correct()).isTrue();
        assertThat(frozenOption.blankIndex()).isEqualTo(2);
        assertThat(frozenOption.correctGapIndex()).isEqualTo(1);
    }

    @Test
    void freeze_reOrderParagraphs_everyOptionMovesToADifferentIndexThanItsOrderIndex() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.RE_ORDER_PARAGRAPHS, null, 4);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionFreezeView view = service.freeze(publicId);

        assertThat(view.options()).hasSize(4);
        for (int arrayIndex = 0; arrayIndex < view.options().size(); arrayIndex++) {
            assertThat(view.options().get(arrayIndex).orderIndex())
                    .as("array index %d must not hold the option whose orderIndex identity equals that index", arrayIndex)
                    .isNotEqualTo(arrayIndex);
        }
        assertThat(view.options().stream().map(QuestionFreezeView.Option::orderIndex))
                .containsExactlyInAnyOrder(0, 1, 2, 3);
    }

    @Test
    void freeze_nonReorderTaskType_naturalOrderPreserved() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.MC_READING_MULTIPLE, null, 4);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionFreezeView view = service.freeze(publicId);

        assertThat(view.options().stream().map(QuestionFreezeView.Option::orderIndex))
                .containsExactly(0, 1, 2, 3);
    }

    // ------------------------------------------------------------------
    // publish/archive/unarchive — Plan B Phase 1 (platform-only lifecycle)
    // ------------------------------------------------------------------

    @Test
    void publish_incompleteQuestion_throwsAndKeepsDraft() {
        UUID publicId = UUID.randomUUID();
        // REPEAT_SENTENCE requires an audio prompt; none set here.
        Question question = questionWithOptions(PteTaskType.REPEAT_SENTENCE, null, 0);
        question.setStatus(QuestionStatus.DRAFT);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.publish(publicId, platformAdminCaller))
                .isInstanceOf(QuestionValidationException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void publish_byPlatformCaller_succeeds() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.DRAFT);
        question.setPromptText("read this aloud");
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionResponse response = service.publish(publicId, platformAdminCaller);

        assertThat(response.status()).isEqualTo("APPROVED");
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.APPROVED);
    }

    @Test
    void publish_byHostCaller_forbidden() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.DRAFT);

        assertThatThrownBy(() -> service.publish(publicId, hostCaller))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void create_byAcademicStaffStoresTheAuthenticatedAuthor() {
        UUID staffId = UUID.randomUUID();
        CurrentUser staff = new CurrentUser(staffId, null, List.of("ACADEMIC_STAFF"));
        when(questionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        QuestionResponse response = service.create(new CreateQuestionRequest(
                "READ_ALOUD", "prompt", null, null, null, null, null, null, null), staff);

        ArgumentCaptor<Question> captor = ArgumentCaptor.forClass(Question.class);
        org.mockito.Mockito.verify(questionRepository).save(captor.capture());
        assertThat(captor.getValue().getAuthorUserPublicId()).isEqualTo(staffId);
        assertThat(response.status()).isEqualTo("DRAFT");
    }

    @Test
    void academicManagerCannotApproveOwnQuestion() {
        UUID managerId = UUID.randomUUID();
        CurrentUser manager = new CurrentUser(managerId, null, List.of("ACADEMIC_MANAGER"));
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setPublicId(publicId);
        question.setStatus(QuestionStatus.PENDING_APPROVAL);
        question.setAuthorUserPublicId(managerId);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.approve(publicId, manager))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(com.pte.itembank.internal.constant.ItembankConstants.ACADEMIC_SELF_APPROVAL_FORBIDDEN);
    }

    @Test
    void academicManagerCanApproveAnotherAuthorsQuestion() {
        UUID authorId = UUID.randomUUID();
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setPublicId(publicId);
        question.setStatus(QuestionStatus.PENDING_APPROVAL);
        question.setAuthorUserPublicId(authorId);
        question.setPromptText("read this aloud");
        question.setRevisionGroupPublicId(UUID.randomUUID());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));
        when(questionRepository.findByRevisionGroupPublicIdAndCurrentTrueAndPublicIdNot(any(), any()))
                .thenReturn(List.of());

        QuestionResponse response = service.approve(publicId, manager);

        assertThat(response.status()).isEqualTo("APPROVED");
        assertThat(question.getAuthorUserPublicId()).isEqualTo(authorId);
    }

    @Test
    void publish_archivedQuestion_rejectedWithInvalidTransition() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setAudioPromptRef(UUID.randomUUID());
        question.setStatus(QuestionStatus.ARCHIVED);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.publish(publicId, platformAdminCaller))
                .isInstanceOf(InvalidQuestionStatusTransitionException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
    }

    @Test
    void publish_alreadyApproved_isIdempotentNoOp() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setAudioPromptRef(UUID.randomUUID());
        question.setStatus(QuestionStatus.APPROVED);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        QuestionResponse response = service.publish(publicId, platformAdminCaller);

        assertThat(response.status()).isEqualTo("APPROVED");
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.APPROVED);
    }

    @Test
    void publish_revision_archivesSupersededQuestion() {
        UUID publicId = UUID.randomUUID();
        UUID previousPublicId = UUID.randomUUID();
        Question previous = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        previous.setPublicId(previousPublicId);
        previous.setStatus(QuestionStatus.APPROVED);
        previous.setCurrent(true);

        Question revision = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        revision.setStatus(QuestionStatus.DRAFT);
        revision.setPromptText("read this revision aloud");
        revision.setSupersedesPublicId(previousPublicId);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(revision));
        when(questionRepository.findWithOptionsByPublicId(previousPublicId)).thenReturn(Optional.of(previous));

        service.publish(publicId, platformAdminCaller);

        assertThat(revision.getStatus()).isEqualTo(QuestionStatus.APPROVED);
        assertThat(previous.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
        assertThat(previous.isCurrent()).isFalse();
    }

    @Test
    void archive_fromRestoredDraftOrApproved_succeeds() {
        UUID draftId = UUID.randomUUID();
        Question draft = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        draft.setStatus(QuestionStatus.DRAFT);
        draft.setEverPublished(true);
        when(questionRepository.findWithOptionsByPublicId(draftId)).thenReturn(Optional.of(draft));

        service.archive(draftId, platformCaller);

        assertThat(draft.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);

        UUID approvedId = UUID.randomUUID();
        Question approved = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        approved.setStatus(QuestionStatus.APPROVED);
        when(questionRepository.findWithOptionsByPublicId(approvedId)).thenReturn(Optional.of(approved));

        service.archive(approvedId, platformCaller);

        assertThat(approved.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
    }

    @Test
    void archive_newOrUnknownDraft_isRejected() {
        for (Boolean provenance : new Boolean[] {false, null}) {
            UUID publicId = UUID.randomUUID();
            Question draft = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
            draft.setStatus(QuestionStatus.DRAFT);
            draft.setEverPublished(provenance);
            when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(draft));
            assertThatThrownBy(() -> service.archive(publicId, platformCaller))
                    .isInstanceOf(com.pte.itembank.internal.exception.InvalidQuestionStatusTransitionException.class);
            assertThat(draft.getStatus()).isEqualTo(QuestionStatus.DRAFT);
        }
    }

    @Test
    void archive_alreadyArchived_isIdempotentNoOp() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.ARCHIVED);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        service.archive(publicId, platformCaller);

        assertThat(question.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
    }

    @Test
    void archive_byHostCaller_forbidden() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.DRAFT);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.archive(publicId, hostCaller))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void unarchive_archivedQuestion_becomesDraft_notApproved() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.ARCHIVED);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        service.unarchive(publicId, platformCaller);

        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void unarchive_draftOrApproved_rejectedWithInvalidTransition() {
        UUID draftId = UUID.randomUUID();
        Question draft = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        draft.setStatus(QuestionStatus.DRAFT);
        when(questionRepository.findWithOptionsByPublicId(draftId)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.unarchive(draftId, platformCaller))
                .isInstanceOf(InvalidQuestionStatusTransitionException.class);

        UUID approvedId = UUID.randomUUID();
        Question approved = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        approved.setStatus(QuestionStatus.APPROVED);
        when(questionRepository.findWithOptionsByPublicId(approvedId)).thenReturn(Optional.of(approved));

        assertThatThrownBy(() -> service.unarchive(approvedId, platformCaller))
                .isInstanceOf(InvalidQuestionStatusTransitionException.class);
    }

    @Test
    void archiveAndUnarchive_publishedQuestion_allowedForItsAdminAuthorAndAnotherManager() {
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        for (CurrentUser caller : List.of(platformAdminCaller, manager)) {
            UUID publicId = UUID.randomUUID();
            Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
            question.setStatus(QuestionStatus.APPROVED);
            question.setAuthorUserPublicId(platformAdminCaller.userId());
            when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

            service.archive(publicId, caller);
            assertThat(question.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);

            service.unarchive(publicId, caller);
            assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
        }
    }

    @Test
    void archive_publishedQuestion_forbiddenForItsManagerAuthorAndForStaff() {
        CurrentUser author = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        CurrentUser staff = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.APPROVED);
        question.setAuthorUserPublicId(author.userId());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        for (CurrentUser caller : List.of(author, staff)) {
            assertThatThrownBy(() -> service.archive(publicId, caller))
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.APPROVED);
    }

    @Test
    void unarchive_neverPublishedQuestionOfAnotherAuthor_forbiddenForManager() {
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.ARCHIVED);
        question.setAuthorUserPublicId(UUID.randomUUID());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.unarchive(publicId, manager))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
    }

    @Test
    void unarchive_byHostCaller_forbidden() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setStatus(QuestionStatus.ARCHIVED);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.unarchive(publicId, hostCaller))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.ARCHIVED);
    }

    // ------------------------------------------------------------------
    // countPublishedByTaskTypes / randomPublishedQuestionIds — generation facade
    // ------------------------------------------------------------------

    @Test
    void countPublishedByTaskTypes_excludesDraftArchivedAndPrivate() {
        Set<PteTaskType> taskTypes = Set.of(PteTaskType.READ_ALOUD, PteTaskType.WRITE_ESSAY);
        TaskTypeCountProjection row = projection("READ_ALOUD", 3);
        when(questionRepository.countPublishedSharedGroupedByTaskType(anySet())).thenReturn(List.of(row));

        Map<PteTaskType, Long> counts = service.countPublishedByTaskTypes(taskTypes);

        assertThat(counts).containsEntry(PteTaskType.READ_ALOUD, 3L);
        assertThat(counts).containsEntry(PteTaskType.WRITE_ESSAY, 0L);
    }

    @Test
    void randomPublishedQuestionIds_returnsAtMostNPublishedSharedIds() {
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        when(questionRepository.randomPublishedSharedIdsByTaskType(eq("READ_ALOUD"), eq(5)))
                .thenReturn(List.of(id1, id2));

        List<UUID> ids = service.randomPublishedQuestionIds(PteTaskType.READ_ALOUD, 5);

        assertThat(ids).containsExactly(id1, id2);
    }

    @Test
    void generationFacades_neverTakeACurrentUserParameter() throws NoSuchMethodException {
        assertThatThrownBy(() -> ItembankService.class.getMethod(
                "countPublishedByTaskTypes", Set.class, CurrentUser.class))
                .isInstanceOf(NoSuchMethodException.class);
        assertThatThrownBy(() -> ItembankService.class.getMethod(
                "randomPublishedQuestionIds", PteTaskType.class, int.class, CurrentUser.class))
                .isInstanceOf(NoSuchMethodException.class);
    }

    // ------------------------------------------------------------------
    // pool — fixed at creation, EXAM-only for exam generation
    // ------------------------------------------------------------------

    @Test
    void create_withoutPool_defaultsToExam() {
        when(questionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        QuestionResponse response = service.create(new CreateQuestionRequest(
                "READ_ALOUD", "prompt", null, null, null, null, null, null, null), platformCaller);

        assertThat(response.pool()).isEqualTo("EXAM");
    }

    @Test
    void create_withPracticePool_persistsPracticePool() {
        when(questionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        QuestionResponse response = service.create(new CreateQuestionRequest(
                "READ_ALOUD", null, "prompt", null, null, null, null, null, null, null, "practice"),
                platformCaller);

        assertThat(response.pool()).isEqualTo("PRACTICE");
    }

    @Test
    void create_withUnknownPool_rejected() {
        CreateQuestionRequest request = new CreateQuestionRequest(
                "READ_ALOUD", null, "prompt", null, null, null, null, null, null, null, "MOCK");

        assertThatThrownBy(() -> service.create(request, platformCaller))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void createRevision_keepsTheSourcePool() {
        UUID publicId = UUID.randomUUID();
        Question source = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        source.setPublicId(publicId);
        source.setPool(QuestionPool.PRACTICE);
        source.setCurrent(true);
        source.setTaskTypeKey("READ_ALOUD");
        source.setTaskTypeSection("SPEAKING");
        source.setRevisionGroupPublicId(UUID.randomUUID());
        source.setAuthorUserPublicId(platformAdminCaller.userId());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(source));
        when(questionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        QuestionResponse revision = service.createRevision(publicId, platformAdminCaller);

        assertThat(revision.pool()).isEqualTo("PRACTICE");
        assertThat(revision.previouslyPublished()).isTrue();
    }

    @Test
    void createRevision_byAnotherAcademicAuthor_succeedsAndOwnsTheDraft() {
        UUID publicId = UUID.randomUUID();
        Question source = publishedSource(publicId);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(source));
        when(questionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.createRevision(publicId, platformCaller);

        ArgumentCaptor<Question> saved = ArgumentCaptor.forClass(Question.class);
        org.mockito.Mockito.verify(questionRepository).save(saved.capture());
        assertThat(saved.getValue().getAuthorUserPublicId()).isEqualTo(platformCaller.userId());
        assertThat(saved.getValue().getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void createRevision_byHostCaller_forbidden() {
        UUID publicId = UUID.randomUUID();
        when(questionRepository.findWithOptionsByPublicId(publicId))
                .thenReturn(Optional.of(publishedSource(publicId)));

        assertThatThrownBy(() -> service.createRevision(publicId, hostCaller))
                .isInstanceOf(AccessDeniedException.class);
    }

    private Question publishedSource(UUID publicId) {
        Question source = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        source.setPublicId(publicId);
        source.setCurrent(true);
        source.setTaskTypeKey("READ_ALOUD");
        source.setTaskTypeSection("SPEAKING");
        source.setRevisionGroupPublicId(UUID.randomUUID());
        source.setAuthorUserPublicId(UUID.randomUUID());
        return source;
    }

    @Test
    void update_draftAvailabilityFlags_movesQuestionBetweenExamAndPractice() {
        UUID publicId = UUID.randomUUID();
        Question draft = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        draft.setPublicId(publicId);
        draft.setStatus(QuestionStatus.DRAFT);
        draft.setEverPublished(false);
        draft.setAvailableForExam(true);
        draft.setAuthorUserPublicId(platformAdminCaller.userId());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(draft));

        QuestionResponse response = service.update(publicId, new UpdateQuestionRequest(
                "prompt", null, null, null, null, null, null, List.of(), null, true, false),
                platformAdminCaller);

        assertThat(response.availableForPractice()).isTrue();
        assertThat(response.availableForExam()).isFalse();
        assertThat(response.pool()).isEqualTo("EXAM");
        assertThat(response.previouslyPublished()).isFalse();
        assertThat(draft.isAvailabilityFlagsExplicit()).isTrue();
    }

    @Test
    void update_approvedQuestionAvailability_rejected() {
        UUID publicId = UUID.randomUUID();
        Question approved = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        approved.setPublicId(publicId);
        approved.setAuthorUserPublicId(platformAdminCaller.userId());
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(approved));

        assertThatThrownBy(() -> service.update(publicId, new UpdateQuestionRequest(
                "prompt", null, null, null, null, null, null, List.of(), null, true, false),
                platformAdminCaller)).isInstanceOf(InvalidQuestionStatusTransitionException.class);
    }

    @Test
    void listAccessiblePage_passesThePoolFilterToTheRepository() {
        when(questionRepository.findPagePublicIdsByAiGenerated(isNull(), isNull(), isNull(), eq(QuestionPool.PRACTICE),
                eq(""), isNull(UUID.class), isNull(CefrLevel.class), isNull(Boolean.class), any(), anyBoolean(),
                any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PagedResult<QuestionResponse> result = service.listAccessible(
                platformCaller, 0, 20, null, null, null, null, "PRACTICE");

        assertThat(result.data()).isEmpty();
    }

    @Test
    void listAccessiblePage_keepsDraftsToTheirAuthorAndSubmittedQuestionsToTheirAuthorAndReviewers() {
        CurrentUser staff = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        when(questionRepository.findPagePublicIdsByAiGenerated(any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.listAccessible(staff, 0, 20, null, null, null, null);
        service.listAccessible(manager, 0, 20, null, null, null, null);
        service.listAccessible(platformAdminCaller, 0, 20, null, null, null, null);

        // Staff: own drafts (and ownerless ones); past the draft, own and ownerless questions only.
        verify(questionRepository).findPagePublicIdsByAiGenerated(any(), any(), any(), any(), any(), any(), any(),
                any(), eq(staff.userId()), eq(true), eq(staff.userId()), any(Pageable.class));
        // Reviewers: own drafts only, every submitted question; the admin no longer sees others' drafts.
        verify(questionRepository).findPagePublicIdsByAiGenerated(any(), any(), any(), any(), any(), any(), any(),
                any(), eq(manager.userId()), eq(false), isNull(UUID.class), any(Pageable.class));
        verify(questionRepository).findPagePublicIdsByAiGenerated(any(), any(), any(), any(), any(), any(), any(),
                any(), eq(platformAdminCaller.userId()), eq(false), isNull(UUID.class), any(Pageable.class));
    }

    @Test
    void listAccessiblePage_unknownPoolFilter_rejected() {
        assertThatThrownBy(() -> service.listAccessible(platformCaller, 0, 20, null, null, null, null, "MOCK"))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void freeze_practiceQuestionIsNeverAvailableForExams() {
        UUID publicId = UUID.randomUUID();
        Question question = questionWithOptions(PteTaskType.READ_ALOUD, null, 0);
        question.setPool(QuestionPool.PRACTICE);
        when(questionRepository.findWithOptionsByPublicId(publicId)).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.freeze(publicId)).isInstanceOf(QuestionNotFoundException.class);
    }

    private TaskTypeCountProjection projection(String taskType, long count) {
        return new TaskTypeCountProjection() {
            @Override
            public String getTaskType() {
                return taskType;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }
}
