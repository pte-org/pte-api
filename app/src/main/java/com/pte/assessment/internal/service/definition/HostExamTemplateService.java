package com.pte.assessment.internal.service.definition;

import com.pte.assessment.ActiveRubricVersionPin;
import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.ExamDefinitionItem;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.domain.enums.TemplatePolicy;
import com.pte.assessment.dto.request.CreateHostExamTemplateRequest;
import com.pte.assessment.dto.request.NormalizeSkillWeightsRequest;
import com.pte.assessment.dto.request.ReplaceExamDefinitionItemsRequest;
import com.pte.assessment.dto.response.ExamDefinitionFeasibilityResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.assessment.dto.response.SkillWeightSuggestionResponse;
import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.assessment.internal.service.timing.PartTimeRules;
import com.pte.assessment.internal.exception.ExamDefinitionConcurrentModificationException;
import com.pte.assessment.internal.exception.ExamDefinitionNotDraftException;
import com.pte.assessment.internal.exception.ExamDefinitionNotFoundException;
import com.pte.assessment.internal.exception.ExamDefinitionValidationException;
import com.pte.assessment.internal.exception.NoActiveExamDefinitionException;
import com.pte.assessment.internal.mapper.ExamDefinitionMapper;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.assessment.internal.service.standard.HostTemplateLabeler;
import com.pte.itembank.ItembankService;
import com.pte.itembank.TaskTypeStimulusService;
import com.pte.itembank.QuestionTypeService;
import com.pte.itembank.TaskRuntimeProfileService;
import com.pte.itembank.TaskTypeCodeCompatibility;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Templates a host builds for its own tenant. A host starts from a copy of the platform default template and
 * may only remove task types from it; it can never see or use another tenant's template. Host templates need
 * no platform approval — they go live as soon as they pass the same readiness checks as any template — and any
 * number of them can be ACTIVE at once (the "single ACTIVE" rule belongs to the platform default only).
 */
@Service
public class HostExamTemplateService {

    private static final String CODE_PREFIX = "HOST_";
    /** Matches the limit on {@code CreateHostExamTemplateRequest.name}. */
    private static final int MAX_NAME_LENGTH = 255;

    private final ExamDefinitionRepository repository;
    private final HostTemplateLabeler labeler;
    private final ExamDefinitionService examDefinitionService;
    private final QuestionTypeService questionTypeService;
    private final HostExamTemplateAudit audit;
    private final Clock clock;
    private final ExamDefinitionValidator validator;
    private final ExamDefinitionItemMapper itemMapper;
    private final RubricVersionPinning rubricPinning;

    /** Compatibility constructor without audio labels or a rubric pin port (creating a template then fails). */
    public HostExamTemplateService(ExamDefinitionRepository repository, QuestionTypeService questionTypeService,
            TaskRuntimeProfileService runtimeProfileService, ItembankService itembankService,
            AuditLogService auditLogService, Clock clock, ExamDefinitionService examDefinitionService) {
        this(repository, questionTypeService, runtimeProfileService, itembankService, auditLogService, clock,
                examDefinitionService, null, null);
    }

    @Autowired
    public HostExamTemplateService(ExamDefinitionRepository repository, QuestionTypeService questionTypeService,
            TaskRuntimeProfileService runtimeProfileService, ItembankService itembankService,
            AuditLogService auditLogService, Clock clock, ExamDefinitionService examDefinitionService,
            TaskTypeStimulusService stimulusService, ActiveRubricVersionPin activeRubricVersionPin) {
        this.rubricPinning = new RubricVersionPinning(activeRubricVersionPin);
        this.labeler = new HostTemplateLabeler(repository, stimulusService);
        this.repository = repository;
        this.examDefinitionService = examDefinitionService;
        this.questionTypeService = questionTypeService;
        this.audit = new HostExamTemplateAudit(auditLogService);
        this.clock = clock;
        this.validator = new ExamDefinitionValidator(questionTypeService, runtimeProfileService, itembankService);
        this.itemMapper = new ExamDefinitionItemMapper(validator);
    }

    @Transactional(readOnly = true)
    public List<ExamDefinitionResponse> list(CurrentUser caller) {
        return labeler.label(repository.findAllByTenantIdOrderByCodeAscVersionDesc(requireTenant(caller)));
    }

    @Transactional(readOnly = true)
    public ExamDefinitionResponse get(UUID publicId, CurrentUser caller) {
        return labeler.label(List.of(findOwned(publicId, caller))).get(0);
    }

    /** Per task type: how many published questions exist against how many the template needs. */
    @Transactional(readOnly = true)
    public ExamDefinitionFeasibilityResponse feasibility(UUID publicId, CurrentUser caller) {
        findOwned(publicId, caller);
        return examDefinitionService.getTemplateFeasibility(publicId);
    }

    /** Suggests how to rebalance skill columns for the host's unsaved rows; computes only, writes nothing. */
    public SkillWeightSuggestionResponse suggestSkillWeights(NormalizeSkillWeightsRequest request,
            CurrentUser caller) {
        requireTenant(caller);
        return SkillWeightNormalizer.suggest(request.items());
    }

    /** Keys of the task types in use; an empty list when the catalog is not wired (tests). */
    @Transactional(readOnly = true)
    public List<String> activeTaskTypeKeys() {
        return questionTypeService == null ? List.of() : questionTypeService.listActiveTaskTypeKeys();
    }

    /** New template that starts as a copy of the ACTIVE platform default and keeps the default's rubric pin. */
    @Transactional
    public ExamDefinitionResponse createFromDefault(CreateHostExamTemplateRequest request, CurrentUser caller) {
        UUID tenantId = requireTenant(caller);
        ExamDefinition base = repository.findWithItemsByStatusAndTenantIdIsNull(ExamDefinitionStatus.ACTIVE)
                .orElseThrow(NoActiveExamDefinitionException::new);

        ExamDefinition draft = newDraft(tenantId, base, base.getPublicId(), request.name().trim(), caller);
        ExamDefinition saved = save(draft);
        audit.record(caller, ExamDefinitionConstants.AUDIT_CREATED, saved, "Created host template from default version "
                + base.getVersion());
        return ExamDefinitionMapper.toResponse(saved);
    }

    /**
     * Copies one of the host's own templates into a DRAFT with its own code, so activating it never retires the
     * original. The copy keeps the source's rubric pin.
     */
    @Transactional
    public ExamDefinitionResponse cloneToDraft(UUID publicId, CurrentUser caller) {
        ExamDefinition source = findOwned(publicId, caller);
        ExamDefinition draft = newDraft(source.getTenantId(), source, source.getBaseDefinitionPublicId(),
                copyName(source.getName()), caller);
        ExamDefinition saved = save(draft);
        audit.record(caller, ExamDefinitionConstants.AUDIT_CLONED, saved, "Cloned from template '" + source.getName()
                + "' version " + source.getVersion());
        return ExamDefinitionMapper.toResponse(saved);
    }

    private static String copyName(String sourceName) {
        String suffix = " (copy)";
        String base = sourceName.length() + suffix.length() > MAX_NAME_LENGTH
                ? sourceName.substring(0, MAX_NAME_LENGTH - suffix.length())
                : sourceName;
        return base + suffix;
    }

    /** Replaces a DRAFT's name and items; every task type must exist in the template's base default. */
    @Transactional
    public ExamDefinitionResponse replaceItems(UUID publicId, ReplaceExamDefinitionItemsRequest request,
            CurrentUser caller) {
        ExamDefinition template = findOwned(publicId, caller);
        requireDraft(template);
        try {
            template.setName(request.name().trim());
            template.getItems().clear();
            request.items().forEach(item -> template.addItem(itemMapper.toEntity(item)));
            PartTimeRules.apply(template, request.readingSeconds(), request.listeningSeconds());
            validator.validateCatalog(template, false);
            validator.validateWithinBase(template, requireBase(template));
        } catch (ExamDefinitionValidationException ex) {
            audit.failure(caller, template, ex);
            throw ex;
        }
        ExamDefinition saved = repository.save(template);
        audit.record(caller, ExamDefinitionConstants.AUDIT_UPDATED, saved, "Updated draft version " + saved.getVersion());
        return ExamDefinitionMapper.toResponse(saved);
    }

    @Transactional
    public void deleteDraft(UUID publicId, CurrentUser caller) {
        ExamDefinition template = findOwned(publicId, caller);
        requireDraft(template);
        audit.record(caller, ExamDefinitionConstants.AUDIT_DELETED, template, "Deleted draft version " + template.getVersion());
        repository.delete(template);
    }

    /**
     * Makes a DRAFT (or a RETIRED version) usable for exams. Other ACTIVE versions of the same template family are
     * retired; the host's other templates stay as they are.
     */
    @Transactional
    public ExamDefinitionResponse activate(UUID publicId, CurrentUser caller) {
        ExamDefinition target = findOwned(publicId, caller);
        if (target.getStatus() != ExamDefinitionStatus.DRAFT && target.getStatus() != ExamDefinitionStatus.RETIRED) {
            throw new ExamDefinitionNotDraftException();
        }
        try {
            validator.validateCatalog(target, true);
            validator.validateWithinBase(target, requireBase(target));
            ExamDefinitionActivationValidator.validate(target);
            validator.validateQuestionBank(target);
        } catch (ExamDefinitionValidationException ex) {
            audit.failure(caller, target, ex);
            throw ex;
        }

        repository.findAllByCodeForUpdate(target.getCode());
        repository.findAllWithItemsByTenantIdAndCodeAndStatus(target.getTenantId(), target.getCode(),
                        ExamDefinitionStatus.ACTIVE).stream()
                .filter(active -> !active.getPublicId().equals(target.getPublicId()))
                .forEach(active -> {
                    active.setStatus(ExamDefinitionStatus.RETIRED);
                    repository.saveAndFlush(active);
                    audit.record(caller, ExamDefinitionConstants.AUDIT_RETIRED, active, "Retired version "
                            + active.getVersion() + " after activating version " + target.getVersion());
                });
        target.setStatus(ExamDefinitionStatus.ACTIVE);
        ExamDefinition saved = save(target);
        if (questionTypeService != null) {
            questionTypeService.recordPublishedUse(
                    saved.getItems().stream().map(this::logicalTaskKey).distinct().toList(), clock.instant());
        }
        audit.record(caller, ExamDefinitionConstants.AUDIT_ACTIVATED, saved, "Activated version " + saved.getVersion());
        return ExamDefinitionMapper.toResponse(saved);
    }

    /** Stops offering an ACTIVE template for new exams; exams already built from it keep working. */
    @Transactional
    public ExamDefinitionResponse retire(UUID publicId, CurrentUser caller) {
        ExamDefinition template = findOwned(publicId, caller);
        if (template.getStatus() != ExamDefinitionStatus.ACTIVE) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.HOST_TEMPLATE_NOT_ACTIVE);
        }
        template.setStatus(ExamDefinitionStatus.RETIRED);
        ExamDefinition saved = save(template);
        audit.record(caller, ExamDefinitionConstants.AUDIT_RETIRED, saved, "Retired version " + saved.getVersion());
        return ExamDefinitionMapper.toResponse(saved);
    }

    /** A new template family (own code, version 1) copying the items, CEFR mix and rubric pin of {@code source}. */
    private ExamDefinition newDraft(UUID tenantId, ExamDefinition source, UUID basePublicId, String name,
            CurrentUser caller) {
        ExamDefinition draft = new ExamDefinition();
        draft.setCode(generateCode(tenantId));
        draft.setVersion(1);
        draft.setName(name);
        draft.setStatus(ExamDefinitionStatus.DRAFT);
        draft.setTemplatePolicy(TemplatePolicy.CUSTOM);
        draft.setTenantId(tenantId);
        draft.setBaseDefinitionPublicId(basePublicId);
        draft.setAuthorUserPublicId(caller.userId());
        draft.setCefrTargets(new java.util.ArrayList<>(source.getCefrTargets()));
        draft.setReadingSeconds(source.getReadingSeconds());
        draft.setListeningSeconds(source.getListeningSeconds());
        draft.setRubricVersionPublicId(rubricPinning.inheritedFrom(source.getRubricVersionPublicId()));
        // A task type retired since the default was published would make every save fail, so it is left out and the
        // weight it carried is shared out among the rest of its column.
        List<ExamDefinitionItem> kept = source.getItems().stream()
                .filter(item -> questionTypeService == null || questionTypeService.isActive(logicalTaskKey(item)))
                .map(itemMapper::copyItem)
                .toList();
        if (kept.size() < source.getItems().size()) {
            HostTemplateWeights.rebalance(kept);
        }
        for (int index = 0; index < kept.size(); index++) {
            kept.get(index).setSequence(index + 1);
        }
        kept.forEach(draft::addItem);
        return draft;
    }

    /** A template of another tenant (or a platform default) is reported as not found, never as forbidden. */
    private ExamDefinition findOwned(UUID publicId, CurrentUser caller) {
        return repository.findWithItemsByPublicIdAndTenantId(publicId, requireTenant(caller))
                .orElseThrow(ExamDefinitionNotFoundException::new);
    }

    private ExamDefinition requireBase(ExamDefinition template) {
        UUID baseId = template.getBaseDefinitionPublicId();
        if (baseId == null) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.HOST_TEMPLATE_NO_BASE);
        }
        return repository.findWithItemsByPublicIdAndTenantIdIsNull(baseId)
                .orElseThrow(() -> new ExamDefinitionValidationException(ExamDefinitionConstants.HOST_TEMPLATE_NO_BASE));
    }

    private UUID requireTenant(CurrentUser caller) {
        if (caller == null || caller.tenantId() == null) {
            throw new AccessDeniedException(ExamDefinitionConstants.HOST_TEMPLATE_TENANT_REQUIRED);
        }
        return caller.tenantId();
    }

    private void requireDraft(ExamDefinition template) {
        if (template.getStatus() != ExamDefinitionStatus.DRAFT) {
            throw new ExamDefinitionNotDraftException();
        }
    }

    private String generateCode(UUID tenantId) {
        String tenant = tenantId.toString().replace("-", "").substring(0, 8);
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return CODE_PREFIX + tenant + "_" + random;
    }

    private ExamDefinition save(ExamDefinition template) {
        try {
            return repository.save(template);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException ex) {
            throw new ExamDefinitionConcurrentModificationException();
        }
    }

    private String logicalTaskKey(ExamDefinitionItem item) {
        return item.getTaskTypeKey() == null ? TaskTypeCodeCompatibility.normalizeForLookup(item.getTaskType())
                : TaskTypeCodeCompatibility.normalizeTaskTypeKey(item.getTaskTypeKey());
    }
}
