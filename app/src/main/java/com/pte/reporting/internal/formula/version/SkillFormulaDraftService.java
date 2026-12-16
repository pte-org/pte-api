package com.pte.reporting.internal.formula.version;

import com.pte.reporting.SkillFormula;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.dto.FormulaCreateRequest;
import com.pte.reporting.internal.formula.dto.FormulaUpdateRequest;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Writing a formula. The blocks are checked for syntax each time they are saved; what the scores look like is not
 * judged, since a formula is approved outside the platform first.
 */
@Service
public class SkillFormulaDraftService {

    private final SkillFormulaVersionRepository versions;
    private final SkillFormulaVersionStore store;
    private final SkillFormulaCodec codec;
    private final AuditLogService auditLogService;

    public SkillFormulaDraftService(SkillFormulaVersionRepository versions, SkillFormulaVersionStore store,
                                    SkillFormulaCodec codec, AuditLogService auditLogService) {
        this.versions = versions;
        this.store = store;
        this.codec = codec;
        this.auditLogService = auditLogService;
    }

    /** A new draft holding the given formula; it has to be valid, like every saved one. */
    @Transactional
    public SkillFormulaVersion createDraft(FormulaCreateRequest request, CurrentUser caller) {
        SkillFormulaWorkflowPolicy.author(caller);
        SkillFormula formula = codec.compile(request.blocks(), request.rounding());
        return store.save(SkillFormulaVersion.draft(versions.findMaxVersionNo() + 1, request.name().strip(),
                codec.encode(request.blocks()), formula.expression(), request.rounding(), caller.userId()));
    }

    @Transactional
    public SkillFormulaVersion updateDraft(UUID id, FormulaUpdateRequest request, CurrentUser caller) {
        SkillFormulaWorkflowPolicy.author(caller);
        SkillFormulaVersion version = store.findChangeable(id, Set.of(Status.DRAFT, Status.REJECTED));
        SkillFormulaVersionStore.requireLockVersion(version, request.lockVersion());
        SkillFormula formula = codec.compile(request.blocks(), request.rounding());
        version.revise(request.name().strip(), codec.encode(request.blocks()), formula.expression(),
                request.rounding(), caller.userId());
        return store.save(version);
    }

    /** Removes a draft from the list. The row is kept, so its version number is not used again. */
    @Transactional
    public void discard(UUID id, CurrentUser caller) {
        SkillFormulaWorkflowPolicy.author(caller);
        SkillFormulaVersion version = store.findChangeable(id, Set.of(Status.DRAFT));
        version.setDeleted(true);
        store.save(version);
        auditLogService.record(caller, FormulaConstants.AUDIT_AGGREGATE, id.toString(),
                FormulaConstants.AUDIT_DISCARD, FormulaConstants.AUDIT_DISCARD_SUMMARY);
    }
}
