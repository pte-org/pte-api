package com.pte.itembank.internal.service.lifecycle;

import com.pte.itembank.domain.Question;
import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.domain.enums.QuestionStatus;
import com.pte.itembank.dto.request.RejectQuestionRequest;
import com.pte.itembank.internal.constant.ItembankConstants;
import com.pte.itembank.internal.exception.QuestionValidationException;
import com.pte.itembank.internal.repository.QuestionRepository;
import com.pte.itembank.internal.service.ItembankAccessPolicy;
import com.pte.itembank.internal.service.QuestionMediaReferenceValidator;
import com.pte.itembank.internal.service.QuestionValidationHelper;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 02 (FR-06): the PATCH status action PUBLISH (used by vendor-web ROW_PUBLISH) runs the same checks as
 * submitApproval: CEFR for the Exam channel, full validation, and self-approval for a platform admin only.
 */
class QuestionApprovalServicePublishTest {

    private static final UUID AUTHOR = UUID.randomUUID();

    private final QuestionRepository repository = mock(QuestionRepository.class);
    private QuestionApprovalService service;
    private final CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));

    @BeforeEach
    void setUp() {
        service = new QuestionApprovalService(repository, new QuestionValidationHelper(null),
                new ItembankAccessPolicy(), null, mock(QuestionMediaReferenceValidator.class));
    }

    /** Guards the fixture: a complete, classified question is published by a non-author reviewer. */
    @Test
    void publish_completeQuestionWithCefr_becomesApproved() {
        Question question = draftReadAloud(true, CefrLevel.B1);
        stub(question);

        assertThat(service.publish(question.getPublicId(), manager).status()).isEqualTo("APPROVED");
    }

    @Test
    void publish_examQuestionWithoutCefr_isRejectedAndStaysDraft() {
        Question question = draftReadAloud(true, null);
        stub(question);

        assertThatThrownBy(() -> service.publish(question.getPublicId(), manager))
                .isInstanceOf(QuestionValidationException.class)
                .hasMessage(ItembankConstants.CEFR_LEVEL_REQUIRED);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void publish_practiceOnlyQuestionWithoutCefr_isStillAllowed() {
        Question question = draftReadAloud(false, null);
        stub(question);

        assertThat(service.publish(question.getPublicId(), manager).status()).isEqualTo("APPROVED");
    }

    @Test
    void publish_incompleteQuestion_isRejected() {
        Question question = draftReadAloud(true, CefrLevel.B1);
        question.setPromptText(null);
        stub(question);

        assertThatThrownBy(() -> service.publish(question.getPublicId(), manager))
                .isInstanceOf(QuestionValidationException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    @Test
    void publish_byAdminWhoAuthoredTheQuestion_becomesApproved() {
        Question question = draftReadAloud(true, CefrLevel.B1);
        stub(question);
        CurrentUser adminAuthor = new CurrentUser(AUTHOR, null, List.of("PLATFORM_ADMIN"));

        assertThat(service.publish(question.getPublicId(), adminAuthor).status()).isEqualTo("APPROVED");
    }

    @Test
    void approveAndReject_byAdminWhoAuthoredTheQuestion_areAllowed() {
        CurrentUser adminAuthor = new CurrentUser(AUTHOR, null, List.of("PLATFORM_ADMIN"));
        Question approved = draftReadAloud(true, CefrLevel.B1);
        approved.setStatus(QuestionStatus.PENDING_APPROVAL);
        stub(approved);
        Question rejected = draftReadAloud(true, CefrLevel.B1);
        rejected.setStatus(QuestionStatus.PENDING_APPROVAL);
        stub(rejected);

        assertThat(service.approve(approved.getPublicId(), adminAuthor).status()).isEqualTo("APPROVED");
        assertThat(service.reject(rejected.getPublicId(), new RejectQuestionRequest("typo"), adminAuthor).status())
                .isEqualTo("DRAFT");
    }

    @Test
    void publish_byManagerWhoAuthoredTheQuestion_isDenied() {
        Question question = draftReadAloud(true, CefrLevel.B1);
        stub(question);
        CurrentUser managerAuthor = new CurrentUser(AUTHOR, null, List.of("ACADEMIC_MANAGER"));

        assertThatThrownBy(() -> service.publish(question.getPublicId(), managerAuthor))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
    }

    private void stub(Question question) {
        when(repository.findWithOptionsByPublicId(question.getPublicId())).thenReturn(Optional.of(question));
    }

    private static Question draftReadAloud(boolean availableForExam, CefrLevel cefr) {
        Question question = new Question();
        question.setPublicId(UUID.randomUUID());
        question.setPteTaskType(PteTaskType.READ_ALOUD);
        question.setPromptText("Read this passage aloud.");
        question.setStatus(QuestionStatus.DRAFT);
        question.setAuthorUserPublicId(AUTHOR);
        question.setAvailableForExam(availableForExam);
        question.setCefrLevel(cefr);
        return question;
    }
}
