package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.dto.request.ReplaceExamDefinitionItemsRequest;
import com.pte.assessment.dto.request.UpdateCefrTargetsRequest;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.AUTHOR;
import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.academicManager;
import static com.pte.assessment.internal.service.definition.ExamDefinitionApprovalFixtures.platformTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 02 (FR-05/RF-19): the approval mark ({@code approvedAt}/{@code approvedBy}). Kept in its own file because
 * it needs the new {@code ExamDefinition} accessors, so the other phase tests compile without them.
 */
class ExamDefinitionApprovalMarkTest {

    private final Clock clock = com.pte.TestClocks.fixed();
    private final ExamDefinitionRepository repository = mock(ExamDefinitionRepository.class);
    private ExamDefinitionApprovalWorkflow workflow;
    private ExamDefinitionCommandService commands;

    @BeforeEach
    void setUp() {
        when(repository.save(any(ExamDefinition.class))).thenAnswer(inv -> inv.getArgument(0));
        ExamDefinitionValidator validator = mock(ExamDefinitionValidator.class);
        workflow = new ExamDefinitionApprovalWorkflow(repository, validator, null, null, null, clock);
        commands = new ExamDefinitionCommandService(repository, validator, mock(ExamDefinitionItemMapper.class),
                null, null, mock(RubricVersionPinning.class), null);
    }

    @Test
    void approve_stampsTheMarkWithTheClockAndTheReviewer() {
        ExamDefinition pending = platformTemplate(ExamDefinitionStatus.PENDING_APPROVAL);
        CurrentUser reviewer = academicManager();

        workflow.approve(pending, reviewer);

        assertThat(pending.getApprovedAt()).isEqualTo(clock.instant());
        assertThat(pending.getApprovedBy()).isEqualTo(reviewer.userId());
    }

    @Test
    void activate_approvedDraft_goesActive() {
        ExamDefinition draft = platformTemplate(ExamDefinitionStatus.DRAFT);
        draft.setApprovedAt(clock.instant());
        draft.setApprovedBy(UUID.randomUUID());

        assertThat(workflow.activate(draft, academicManager()).status()).isEqualTo("ACTIVE");
    }

    @Test
    void activate_retiredVersionThatCarriesTheMark_isAllowedAgain() {
        ExamDefinition retired = platformTemplate(ExamDefinitionStatus.RETIRED);
        retired.setApprovedAt(clock.instant());

        assertThat(workflow.activate(retired, academicManager()).status()).isEqualTo("ACTIVE");
    }

    @Test
    void replaceItems_onAnApprovedDraft_clearsTheMark() {
        ExamDefinition draft = approvedDraft();

        commands.replaceItems(draft, new ReplaceExamDefinitionItemsRequest("Renamed", List.of()), authorCaller());

        assertThat(draft.getApprovedAt()).isNull();
        assertThat(draft.getApprovedBy()).isNull();
    }

    @Test
    void updateCefrTargets_onAnApprovedDraft_clearsTheMark() {
        ExamDefinition draft = approvedDraft();

        commands.updateCefrTargets(draft,
                new UpdateCefrTargetsRequest(List.of(new UpdateCefrTargetsRequest.Target("B1", 100))),
                authorCaller());

        assertThat(draft.getApprovedAt()).isNull();
        assertThat(draft.getApprovedBy()).isNull();
    }

    private ExamDefinition approvedDraft() {
        ExamDefinition draft = platformTemplate(ExamDefinitionStatus.DRAFT);
        draft.setApprovedAt(clock.instant());
        draft.setApprovedBy(UUID.randomUUID());
        return draft;
    }

    private CurrentUser authorCaller() {
        return new CurrentUser(AUTHOR, null, List.of("ACADEMIC_MANAGER"));
    }
}
