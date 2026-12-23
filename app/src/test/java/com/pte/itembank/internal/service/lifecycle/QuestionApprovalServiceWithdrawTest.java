package com.pte.itembank.internal.service.lifecycle;

import com.pte.itembank.domain.Question;
import com.pte.itembank.domain.enums.QuestionStatus;
import com.pte.itembank.internal.exception.InvalidQuestionStatusTransitionException;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The author takes their own pending question back to Draft without a reviewer, and nobody else may. */
class QuestionApprovalServiceWithdrawTest {

    private final QuestionRepository repository = mock(QuestionRepository.class);
    private final CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
    private QuestionApprovalService service;

    @BeforeEach
    void setUp() {
        service = new QuestionApprovalService(repository, new QuestionValidationHelper(null),
                new ItembankAccessPolicy(), null, mock(QuestionMediaReferenceValidator.class));
    }

    @Test
    void authorWithdrawsTheirPendingQuestionToDraft() {
        Question question = question(QuestionStatus.PENDING_APPROVAL, manager.userId());

        assertThat(service.withdraw(question.getPublicId(), manager).status()).isEqualTo("DRAFT");
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.DRAFT);
        assertThat(question.getRejectionReason()).isNull();
    }

    @Test
    void anotherUsersPendingQuestionCannotBeWithdrawn() {
        Question question = question(QuestionStatus.PENDING_APPROVAL, UUID.randomUUID());

        assertThatThrownBy(() -> service.withdraw(question.getPublicId(), manager))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(question.getStatus()).isEqualTo(QuestionStatus.PENDING_APPROVAL);
    }

    @Test
    void onlyAPendingQuestionCanBeWithdrawn() {
        for (QuestionStatus status : List.of(QuestionStatus.DRAFT, QuestionStatus.APPROVED, QuestionStatus.ARCHIVED)) {
            Question question = question(status, manager.userId());

            assertThatThrownBy(() -> service.withdraw(question.getPublicId(), manager))
                    .isInstanceOf(InvalidQuestionStatusTransitionException.class);
            assertThat(question.getStatus()).isEqualTo(status);
        }
    }

    private Question question(QuestionStatus status, UUID author) {
        Question question = new Question();
        question.setPublicId(UUID.randomUUID());
        question.setStatus(status);
        question.setAuthorUserPublicId(author);
        when(repository.findWithOptionsByPublicId(question.getPublicId())).thenReturn(Optional.of(question));
        return question;
    }
}
