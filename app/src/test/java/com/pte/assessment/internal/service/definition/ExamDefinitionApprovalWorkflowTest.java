package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.AUTHOR;
import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.academicManager;
import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.platformAdmin;
import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.platformTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Phase 02 (FR-05/RF-19): activation is gated on the approval mark; self-approval is denied for everyone. */
class ExamDefinitionApprovalWorkflowTest {

    private final ExamDefinitionRepository repository = mock(ExamDefinitionRepository.class);
    private ExamDefinitionApprovalWorkflow workflow;

    @BeforeEach
    void setUp() {
        when(repository.save(any(ExamDefinition.class))).thenAnswer(inv -> inv.getArgument(0));
        workflow = new ExamDefinitionApprovalWorkflow(repository, mock(ExamDefinitionValidator.class), null, null,
                null, com.pte.TestClocks.fixed());
    }

    /** Guards the fixture: a valid pending template is approved by a different reviewer. */
    @Test
    void approve_byAnotherReviewer_returnsTheTemplateToDraftReadyForActivation() {
        ExamDefinition pending = platformTemplate(ExamDefinitionStatus.PENDING_APPROVAL);

        assertThat(workflow.approve(pending, academicManager()).status()).isEqualTo("DRAFT");
    }

    @Test
    void approve_byAdminWhoAuthoredTheTemplate_isDenied() {
        ExamDefinition pending = platformTemplate(ExamDefinitionStatus.PENDING_APPROVAL);
        CurrentUser adminAuthor = platformAdmin(AUTHOR);

        assertThatThrownBy(() -> workflow.approve(pending, adminAuthor)).isInstanceOf(AccessDeniedException.class);
        assertThat(pending.getStatus()).isEqualTo(ExamDefinitionStatus.PENDING_APPROVAL);
    }

    @Test
    void activate_byAdminWhoAuthoredTheTemplate_isDenied() {
        ExamDefinition draft = platformTemplate(ExamDefinitionStatus.DRAFT);

        assertThatThrownBy(() -> workflow.activate(draft, platformAdmin(AUTHOR)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void activate_draftThatWasNeverApproved_isRejectedWith409AndNothingIsSaved() {
        ExamDefinition draft = platformTemplate(ExamDefinitionStatus.DRAFT);

        assertThatThrownBy(() -> workflow.activate(draft, academicManager()))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    // A new code, not the "template is not a draft" one.
                    assertThat(ex.getCode()).isNotEqualTo(ExamDefinitionConstants.TEMPLATE_NOT_DRAFT_CODE);
                });
        assertThat(draft.getStatus()).isEqualTo(ExamDefinitionStatus.DRAFT);
        verify(repository, never()).save(any());
    }

    /** The vendor UI (lifecycleMoves RETIRED -> ACTIVE) still re-activates, but only with the mark present. */
    @Test
    void activate_retiredVersionWithoutApprovalMark_isRejectedWith409() {
        ExamDefinition retired = platformTemplate(ExamDefinitionStatus.RETIRED);

        assertThatThrownBy(() -> workflow.activate(retired, academicManager()))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isNotEqualTo(ExamDefinitionConstants.TEMPLATE_NOT_DRAFT_CODE);
                });
        assertThat(retired.getStatus()).isEqualTo(ExamDefinitionStatus.RETIRED);
        verify(repository, never()).save(any());
    }
}
