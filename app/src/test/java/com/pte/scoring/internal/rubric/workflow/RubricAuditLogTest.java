package com.pte.scoring.internal.rubric.workflow;

import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.service.RubricVersionCommandService;
import com.pte.scoring.internal.rubric.workflow.dto.RubricStatusRequest;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-09 / NFR-06 (phase 07): rubric submit, reject and activate each write one row to the shared audit log, in
 * addition to the append-only {@code scoring_rubric_activation_audits} row that activation already writes. A row is
 * written only when the action succeeds, and never carries the rubric parameters.
 *
 * <p>Expected new symbols: constructors
 * {@code RubricVersionCommandService(ScoringRubricVersionRepository, RubricVersionService, RubricParametersValidator,
 * RubricActivationWorkflow, AuditLogService)} and
 * {@code RubricActivationWorkflow(ScoringRubricVersionRepository, RubricVersionService, RubricDiffService,
 * PlatformTransactionManager, AuditLogService)}; constants {@code RubricConstants.RUBRIC_AUDIT_AGGREGATE},
 * {@code RUBRIC_AUDIT_SUBMIT}, {@code RUBRIC_AUDIT_REJECT}, {@code RUBRIC_AUDIT_ACTIVATE}. Audit: five-argument
 * {@code AuditLogService.record(caller, RUBRIC_AUDIT_AGGREGATE, versionPublicId, action, summary)}. Submit and reject
 * are written by {@code RubricVersionCommandService.changeStatus}; activation by {@code RubricActivationWorkflow}
 * inside the activation transaction (so a rolled-back attempt leaves no row). {@link RubricWorkflowFixture} and
 * {@code RubricVersionConcurrencyIT} must be updated for the new constructors.
 */
class RubricAuditLogTest {

    private final RubricWorkflowFixture f = new RubricWorkflowFixture();
    private final AuditLogService audit = mock(AuditLogService.class);
    private final RubricActivationWorkflow activation;
    private final RubricVersionCommandService commands;

    RubricAuditLogTest() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        activation = new RubricActivationWorkflow(f.versions, f.lifecycle, f.diffs, manager, audit);
        commands = new RubricVersionCommandService(f.versions, f.lifecycle, f.validator, activation, audit);
    }

    private void verifyNoAuditRow() {
        verify(audit, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void submitWritesOneAuditRowForTheAuthor() {
        var row = f.add(RubricVersionStatus.DRAFT);
        CurrentUser staff = f.caller("ACADEMIC_STAFF");

        commands.changeStatus(row.getPublicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.SUBMIT, null, null, null), staff);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(audit, times(1)).record(eq(staff), eq(RubricConstants.RUBRIC_AUDIT_AGGREGATE),
                eq(row.getPublicId().toString()), eq(RubricConstants.RUBRIC_AUDIT_SUBMIT), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain(row.getParameters());
    }

    @Test
    void submittingAVersionThatIsNotADraftWritesNoAuditRow() {
        var row = f.add(RubricVersionStatus.PENDING);

        assertThatThrownBy(() -> commands.changeStatus(row.getPublicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.SUBMIT, null, null, null),
                f.caller("ACADEMIC_STAFF"))).isInstanceOf(RuntimeException.class);

        verifyNoAuditRow();
    }

    @Test
    void rejectWritesOneAuditRowForTheReviewer() {
        var row = f.add(RubricVersionStatus.PENDING);
        CurrentUser manager = f.caller("ACADEMIC_MANAGER");

        commands.changeStatus(row.getPublicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.REJECT, "Revise weights.", null, null), manager);

        assertThat(row.getStatus()).isEqualTo(RubricVersionStatus.REJECTED);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(audit, times(1)).record(eq(manager), eq(RubricConstants.RUBRIC_AUDIT_AGGREGATE),
                eq(row.getPublicId().toString()), eq(RubricConstants.RUBRIC_AUDIT_REJECT), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain(row.getParameters());
    }

    @Test
    void aRejectByARoleThatMayNotRejectWritesNoAuditRow() {
        var row = f.add(RubricVersionStatus.PENDING);

        assertThatThrownBy(() -> commands.changeStatus(row.getPublicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.REJECT, "Nope.", null, null),
                f.caller("ACADEMIC_STAFF"))).isInstanceOf(AccessDeniedException.class);

        verifyNoAuditRow();
    }

    @Test
    void aRejectWithoutAReasonWritesNoAuditRow() {
        var row = f.add(RubricVersionStatus.PENDING);

        assertThatThrownBy(() -> commands.changeStatus(row.getPublicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.REJECT, " ", null, null),
                f.caller("ACADEMIC_MANAGER"))).hasMessage("RUBRIC_REJECTION_REASON_INVALID");

        verifyNoAuditRow();
    }

    @Test
    void activateWritesOneSharedAuditRowNextToTheAppendOnlyActivationRow() {
        var candidate = f.add(RubricVersionStatus.PENDING);
        CurrentUser manager = f.caller("ACADEMIC_MANAGER");
        var diff = f.diffs.read(candidate.getPublicId());

        commands.activate(candidate.getPublicId(), new RubricStatusRequest(RubricStatusRequest.Action.ACTIVATE, null,
                diff.expectedActiveVersionPublicId(), diff.diffDigest()), manager);

        assertThat(f.auditRows).hasSize(1);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(audit, times(1)).record(eq(manager), eq(RubricConstants.RUBRIC_AUDIT_AGGREGATE),
                eq(candidate.getPublicId().toString()), eq(RubricConstants.RUBRIC_AUDIT_ACTIVATE),
                summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain(candidate.getParameters());
    }

    @Test
    void aStaleConfirmationWritesNoSharedAuditRow() {
        var candidate = f.add(RubricVersionStatus.PENDING);

        assertThatThrownBy(() -> commands.activate(candidate.getPublicId(), new RubricStatusRequest(
                RubricStatusRequest.Action.ACTIVATE, null, f.active.getPublicId(), "wrong-digest"),
                f.caller("ACADEMIC_MANAGER"))).hasMessage("RUBRIC_DIFF_STALE");

        verifyNoAuditRow();
    }

    @Test
    void selfApprovalIsRefusedAndWritesNoAuditRow() {
        var candidate = f.add(RubricVersionStatus.PENDING);
        var author = new CurrentUser(candidate.getAuthorUserPublicId(), null, List.of("ACADEMIC_MANAGER"));
        var diff = f.diffs.read(candidate.getPublicId());

        assertThatThrownBy(() -> commands.activate(candidate.getPublicId(), new RubricStatusRequest(
                RubricStatusRequest.Action.ACTIVATE, null, diff.expectedActiveVersionPublicId(),
                diff.diffDigest()), author)).hasMessage("RUBRIC_SELF_APPROVAL_FORBIDDEN");

        verifyNoAuditRow();
    }

    @Test
    void activatingAVersionThatIsNotPendingWritesNoAuditRow() {
        var draft = f.add(RubricVersionStatus.DRAFT);
        var diff = f.diffs.read(draft.getPublicId());

        assertThatThrownBy(() -> commands.activate(draft.getPublicId(), new RubricStatusRequest(
                RubricStatusRequest.Action.ACTIVATE, null, diff.expectedActiveVersionPublicId(),
                diff.diffDigest()), f.caller("ACADEMIC_MANAGER"))).isInstanceOf(RuntimeException.class);

        verifyNoAuditRow();
        assertThat(f.auditRows).isEmpty();
    }
}
