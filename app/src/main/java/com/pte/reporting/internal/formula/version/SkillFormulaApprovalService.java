package com.pte.reporting.internal.formula.version;

import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Submitting, approving and rejecting; approval is what puts a formula in force. */
@Service
public class SkillFormulaApprovalService {

    private final SkillFormulaVersionRepository versions;
    private final SkillFormulaVersionStore store;
    private final SkillFormulaCodec codec;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public SkillFormulaApprovalService(SkillFormulaVersionRepository versions, SkillFormulaVersionStore store,
                                       SkillFormulaCodec codec, AuditLogService auditLogService, Clock clock) {
        this.versions = versions;
        this.store = store;
        this.codec = codec;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional
    public SkillFormulaVersion submit(UUID id, CurrentUser caller) {
        SkillFormulaWorkflowPolicy.author(caller);
        SkillFormulaVersion version = store.findChangeable(id, Set.of(Status.DRAFT));
        codec.compileStored(version.getBlocks(), version.getRounding());
        version.markSubmitted(caller.userId(), clock.instant());
        audit(caller, id, FormulaConstants.AUDIT_SUBMIT, FormulaConstants.AUDIT_SUBMIT_SUMMARY);
        return store.save(version);
    }

    /**
     * {@code expectedActiveId} is the version the approver compared against and {@code expectedLockVersion} the
     * candidate they read; if either moved on, the approval is stale. The ACTIVE row is locked, retired and flushed
     * before the candidate turns ACTIVE, so the single-ACTIVE index never sees two.
     */
    @Transactional
    public SkillFormulaVersion activate(UUID id, UUID expectedActiveId, Long expectedLockVersion,
                                        CurrentUser caller) {
        SkillFormulaWorkflowPolicy.decider(caller);
        SkillFormulaVersion active = versions.lockByStatus(Status.ACTIVE)
                .orElseThrow(SkillFormulaVersionStore::concurrentChange);
        SkillFormulaVersion candidate = store.findChangeable(id, Set.of(Status.PENDING));
        SkillFormulaWorkflowPolicy.approver(caller, candidate.getAuthorUserPublicId());
        SkillFormulaVersionStore.requireLockVersion(candidate, expectedLockVersion);
        if (!Objects.equals(active.getPublicId(), expectedActiveId)) {
            throw SkillFormulaVersionStore.concurrentChange();
        }
        codec.compileStored(candidate.getBlocks(), candidate.getRounding());
        Instant now = clock.instant();
        versions.retireActive(now);
        versions.flush();
        candidate.markActive(caller.userId(), now);
        audit(caller, id, FormulaConstants.AUDIT_ACTIVATE, FormulaConstants.AUDIT_ACTIVATE_SUMMARY);
        return store.save(candidate);
    }

    @Transactional
    public SkillFormulaVersion reject(UUID id, CurrentUser caller) {
        SkillFormulaWorkflowPolicy.decider(caller);
        SkillFormulaVersion version = store.findChangeable(id, Set.of(Status.PENDING));
        version.markRejected(caller.userId(), clock.instant());
        audit(caller, id, FormulaConstants.AUDIT_REJECT, FormulaConstants.AUDIT_REJECT_SUMMARY);
        return store.save(version);
    }

    private void audit(CurrentUser caller, UUID id, String action, String summary) {
        auditLogService.record(caller, FormulaConstants.AUDIT_AGGREGATE, id.toString(), action, summary);
    }
}
