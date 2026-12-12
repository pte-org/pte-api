package com.pte.assessment.internal.service.definition;

import com.pte.itembank.TaskTypeObservability;
import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.dto.request.CreateExamDefinitionRequest;
import com.pte.assessment.dto.request.ReplaceExamDefinitionItemsRequest;
import com.pte.assessment.dto.request.UpdateCefrTargetsRequest;
import com.pte.assessment.dto.request.UpdateExamTimeFrameRequest;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.assessment.internal.exception.ExamDefinitionValidationException;
import com.pte.assessment.internal.mapper.ExamDefinitionMapper;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.assessment.internal.service.assembly.CefrTargetRules;
import com.pte.assessment.internal.service.timing.ExamTimeFrameRules;
import com.pte.assessment.internal.service.timing.PartTimeRules;
import com.pte.shared.audit.AuditLogChangeWriter;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.audit.AuditStateChange;
import com.pte.shared.constant.SharedConstants;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityPolicy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;

/**
 * Handles exam definition creation and modification commands: drafting, cloning, item replacement, and deletion.
 */
class ExamDefinitionCommandService {

    private final ExamDefinitionRepository repository;
    private final ExamDefinitionValidator validator;
    private final ExamDefinitionItemMapper itemMapper;
    private final AuditLogService auditLogService;
    private final TaskTypeObservability observability;
    private final RubricVersionPinning rubricPinning;
    private final AuditLogChangeWriter changeWriter;

    ExamDefinitionCommandService(ExamDefinitionRepository repository, ExamDefinitionValidator validator,
            ExamDefinitionItemMapper itemMapper, AuditLogService auditLogService,
            TaskTypeObservability observability, RubricVersionPinning rubricPinning,
            AuditLogChangeWriter changeWriter) {
        this.changeWriter = changeWriter;
        this.observability = observability;
        this.rubricPinning = rubricPinning;
        this.repository = repository;
        this.validator = validator;
        this.itemMapper = itemMapper;
        this.auditLogService = auditLogService;
    }

    /** Creates an empty DRAFT with the platform's next version number, pinned to the ACTIVE rubric version. */
    ExamDefinitionResponse createDraft(CreateExamDefinitionRequest request, CurrentUser caller) {
        requireDraftCreate(caller);
        String code = request.code() == null || request.code().isBlank()
                ? ExamDefinitionCodes.fromName(request.name(), taken -> repository.findMaxVersionByCode(taken) > 0)
                : request.code().trim();
        repository.findAllByCodeForUpdate(code);
        int nextVersion = repository.findMaxPlatformVersion() + 1;

        ExamDefinition draft = new ExamDefinition();
        draft.setCode(code);
        draft.setVersion(nextVersion);
        draft.setName(request.name().trim());
        draft.setStatus(ExamDefinitionStatus.DRAFT);
        draft.setTemplatePolicy(parsePlatformPolicy(request.templatePolicy()));
        draft.setAuthorUserPublicId(caller == null ? null : caller.userId());
        draft.setRubricVersionPublicId(rubricPinning.active());

        ExamDefinition saved = saveOrTranslateConflict(draft);
        auditState(caller, ExamDefinitionConstants.AUDIT_CREATED, saved,
                "Created draft version " + saved.getVersion(), null);
        return ExamDefinitionMapper.toResponse(saved);
    }

    /**
     * Copies every item of source into a new DRAFT of the same code, with the platform's next version number. The clone
     * is a new version of the family, so it pins the ACTIVE rubric version; the source (often ACTIVE or RETIRED) keeps its own pin.
     */
    ExamDefinitionResponse cloneToDraft(ExamDefinition source, CurrentUser caller) {
        requireDraftCreate(caller);
        repository.findAllByCodeForUpdate(source.getCode());
        int nextVersion = repository.findMaxPlatformVersion() + 1;

        ExamDefinition draft = new ExamDefinition();
        draft.setCode(source.getCode());
        draft.setVersion(nextVersion);
        draft.setName(source.getName());
        draft.setStatus(ExamDefinitionStatus.DRAFT);
        draft.setTemplatePolicy(source.getTemplatePolicy());
        draft.setAuthorUserPublicId(caller == null ? null : caller.userId());
        draft.setTimeFrame(source.getTimeFrame());
        draft.setReadingSeconds(source.getReadingSeconds());
        draft.setListeningSeconds(source.getListeningSeconds());
        draft.setCefrTargets(new java.util.ArrayList<>(source.getCefrTargets()));
        source.getItems().forEach(item -> draft.addItem(itemMapper.copyItem(item)));
        draft.setRubricVersionPublicId(rubricPinning.active());

        ExamDefinition saved = saveOrTranslateConflict(draft);
        auditState(caller, ExamDefinitionConstants.AUDIT_CLONED, saved,
                "Cloned from version " + source.getVersion(), ExamDefinitionAuditState.of(source));
        return ExamDefinitionMapper.toResponse(saved);
    }

    /** Sets the CEFR mix of a DRAFT. */
    ExamDefinitionResponse updateCefrTargets(ExamDefinition template, UpdateCefrTargetsRequest request,
            CurrentUser caller) {
        requireDraft(template);
        requireDraftModification(caller, template);
        ExamDefinitionAuditState before = ExamDefinitionAuditState.of(template);
        try {
            template.setCefrTargets(new java.util.ArrayList<>(CefrTargetRules.fromRequest(request)));
        } catch (ExamDefinitionValidationException ex) {
            auditValidationFailure(caller, template, ex);
            throw ex;
        }
        // An edit invalidates the review, so the template must be approved again.
        template.setApprovedAt(null);
        template.setApprovedBy(null);
        ExamDefinition saved = repository.save(template);
        auditState(caller, ExamDefinitionConstants.AUDIT_CEFR_TARGETS_UPDATED, saved,
                "Updated CEFR mix of draft version " + saved.getVersion(), before);
        return ExamDefinitionMapper.toResponse(saved);
    }

    /** Sets the Pearson time window of a DRAFT. */
    ExamDefinitionResponse updateTimeFrame(ExamDefinition template, UpdateExamTimeFrameRequest request,
            CurrentUser caller) {
        requireDraft(template);
        requireDraftModification(caller, template);
        ExamDefinitionAuditState before = ExamDefinitionAuditState.of(template);
        try {
            template.setTimeFrame(ExamTimeFrameRules.fromRequest(request));
        } catch (ExamDefinitionValidationException ex) {
            auditValidationFailure(caller, template, ex);
            throw ex;
        }
        // An edit invalidates the review, so the template must be approved again.
        template.setApprovedAt(null);
        template.setApprovedBy(null);
        ExamDefinition saved = repository.save(template);
        auditState(caller, ExamDefinitionConstants.AUDIT_TIME_FRAME_UPDATED, saved,
                "Updated time frame of draft version " + saved.getVersion(), before);
        return ExamDefinitionMapper.toResponse(saved);
    }

    /** Replaces a DRAFT's name and full item list. */
    ExamDefinitionResponse replaceItems(ExamDefinition template, ReplaceExamDefinitionItemsRequest request,
            CurrentUser caller) {
        requireDraft(template);
        requireDraftModification(caller, template);
        ExamDefinitionAuditState before = ExamDefinitionAuditState.of(template);
        Integer readingSecondsBefore = template.getReadingSeconds();
        Integer listeningSecondsBefore = template.getListeningSeconds();
        try {
            template.setName(request.name());
            if (request.templatePolicy() != null) {
                template.setTemplatePolicy(parsePlatformPolicy(request.templatePolicy()));
            }
            template.getItems().clear();
            request.items().forEach(itemRequest -> template.addItem(itemMapper.toEntity(itemRequest)));
            PartTimeRules.apply(template, request.readingSeconds(), request.listeningSeconds());
            if (!isCustom(template)) {
                ExamDefinitionActivationValidator.validateSkillWeightTotals(template);
            }
            validator.validateCatalog(template, false);
            // An edit invalidates the review, so the template must be approved again. A save that changes nothing
            // (the editor saves before activating) must keep the approval, or activation could never succeed.
            boolean changed = !before.sameContentAs(ExamDefinitionAuditState.of(template))
                    || !java.util.Objects.equals(readingSecondsBefore, template.getReadingSeconds())
                    || !java.util.Objects.equals(listeningSecondsBefore, template.getListeningSeconds());
            if (changed) {
                template.setApprovedAt(null);
                template.setApprovedBy(null);
            }
            ExamDefinition saved = repository.save(template);
            auditState(caller, ExamDefinitionConstants.AUDIT_UPDATED, saved,
                    "Updated draft version " + saved.getVersion(), before);
            return ExamDefinitionMapper.toResponse(saved);
        } catch (ExamDefinitionValidationException ex) {
            auditValidationFailure(caller, template, ex);
            throw ex;
        }
    }

    /** Deletes a DRAFT; ACTIVE and RETIRED versions remain immutable. */
    void deleteDraft(ExamDefinition template, CurrentUser caller) {
        requireDraft(template);
        requireDraftModification(caller, template);
        String deletedSummary = "Deleted draft version " + template.getVersion();
        if (changeWriter != null && caller != null) {
            changeWriter.recordState(caller, stateChange(ExamDefinitionConstants.AUDIT_DELETED, template,
                    deletedSummary, ExamDefinitionAuditState.of(template), null));
        } else {
            audit(caller, ExamDefinitionConstants.AUDIT_DELETED, template, deletedSummary);
        }
        repository.delete(template);
    }

    private void requireDraft(ExamDefinition template) {
        if (template.getStatus() != ExamDefinitionStatus.DRAFT) {
            throw new com.pte.assessment.internal.exception.ExamDefinitionNotDraftException();
        }
    }

    void requireDraftCreate(CurrentUser caller) {
        if (caller != null && !SecurityPolicy.canCreateAcademicDraft(caller)) {
            deny(caller, null, ExamDefinitionConstants.ACADEMIC_DRAFT_WRITE_REQUIRED);
        }
    }

    private void requireDraftModification(CurrentUser caller, ExamDefinition template) {
        if (caller != null && !SecurityPolicy.canModifyAcademicDraft(caller, template.getAuthorUserPublicId())) {
            deny(caller, template, ExamDefinitionConstants.ACADEMIC_DRAFT_WRITE_REQUIRED);
        }
    }

    private boolean isCustom(ExamDefinition template) {
        return template.getTemplatePolicy() == com.pte.assessment.domain.enums.TemplatePolicy.CUSTOM;
    }

    private void deny(CurrentUser caller, ExamDefinition template, String message) {
        if (auditLogService != null && caller != null) {
            auditLogService.recordFailure(caller, ExamDefinitionConstants.AUDIT_AGGREGATE_TYPE,
                    template == null ? "unknown" : String.valueOf(template.getPublicId()),
                    SharedConstants.AUDIT_AUTHORIZATION_DENIED, message);
        }
        throw new AccessDeniedException(message);
    }

    private void audit(CurrentUser caller, String action, ExamDefinition template, String summary) {
        if (auditLogService == null || caller == null || template == null) {
            return;
        }
        auditLogService.record(caller, ExamDefinitionConstants.AUDIT_AGGREGATE_TYPE,
                String.valueOf(template.getPublicId()), action, truncate(summary));
    }

    /** Writes the command with before/after snapshots; falls back to a summary row when no writer is wired. */
    private void auditState(CurrentUser caller, String action, ExamDefinition template, String summary,
            ExamDefinitionAuditState before) {
        if (changeWriter == null || caller == null || template == null) {
            audit(caller, action, template, summary);
            return;
        }
        changeWriter.recordState(caller, stateChange(action, template, summary, before,
                ExamDefinitionAuditState.of(template)));
    }

    private AuditStateChange stateChange(String action, ExamDefinition template, String summary,
            ExamDefinitionAuditState before, ExamDefinitionAuditState after) {
        return new AuditStateChange(ExamDefinitionConstants.AUDIT_AGGREGATE_TYPE,
                String.valueOf(template.getPublicId()), template.getName(), template.getCode(), action,
                truncate(summary), before, after);
    }

    private void auditValidationFailure(CurrentUser caller, ExamDefinition template,
            ExamDefinitionValidationException exception) {
        if (observability != null) {
            observability.templateReadinessFailed();
        }
        if (auditLogService == null || caller == null || template == null) {
            return;
        }
        auditLogService.recordFailure(caller, ExamDefinitionConstants.AUDIT_AGGREGATE_TYPE,
                String.valueOf(template.getPublicId()), ExamDefinitionConstants.AUDIT_VALIDATION_FAILED,
                truncate(exception.getMessage()));
    }

    private String truncate(String summary) {
        if (summary == null) {
            return "";
        }
        return summary.length() <= 500 ? summary : summary.substring(0, 500);
    }

    private ExamDefinition saveOrTranslateConflict(ExamDefinition template) {
        try {
            return repository.save(template);
        } catch (DataIntegrityViolationException | org.springframework.dao.OptimisticLockingFailureException ex) {
            throw new com.pte.assessment.internal.exception.ExamDefinitionConcurrentModificationException();
        }
    }

    /** Admin templates are platform templates, which must hold the whole catalog; CUSTOM is host-only. */
    private com.pte.assessment.domain.enums.TemplatePolicy parsePlatformPolicy(String raw) {
        com.pte.assessment.domain.enums.TemplatePolicy policy = parsePolicy(raw);
        if (policy == com.pte.assessment.domain.enums.TemplatePolicy.CUSTOM) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.PLATFORM_TEMPLATE_POLICY_NOT_CUSTOM);
        }
        return policy;
    }

    private com.pte.assessment.domain.enums.TemplatePolicy parsePolicy(String raw) {
        if (raw == null || raw.isBlank()) {
            return com.pte.assessment.domain.enums.TemplatePolicy.STANDARD_PTE;
        }
        try {
            return com.pte.assessment.domain.enums.TemplatePolicy.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.UNKNOWN_TEMPLATE_POLICY + raw);
        }
    }
}
