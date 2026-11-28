package com.pte.assessment.internal.service;

import com.pte.assessment.domain.BlueprintItem;
import com.pte.assessment.domain.ExamBlueprint;
import com.pte.assessment.domain.enums.BlueprintStatus;
import com.pte.assessment.dto.request.BlueprintItemRequest;
import com.pte.assessment.dto.request.CreateBlueprintRequest;
import com.pte.assessment.dto.request.RejectBlueprintRequest;
import com.pte.assessment.internal.dto.response.BlueprintResponse;
import com.pte.assessment.dto.response.SnapshotResponse;
import com.pte.assessment.internal.constant.AssessmentConstants;
import com.pte.assessment.internal.exception.blueprint.BlueprintNotFoundException;
import com.pte.assessment.internal.exception.blueprint.BlueprintValidationException;
import com.pte.assessment.internal.exception.blueprint.BlueprintVersionConflictException;
import com.pte.assessment.internal.mapper.BlueprintMapper;
import com.pte.assessment.internal.repository.ExamBlueprintRepository;
import com.pte.itembank.ItembankService;
import com.pte.itembank.TaskTypeCodeCompatibility;
import com.pte.itembank.domain.enums.PteSection;
import com.pte.itembank.dto.response.QuestionFreezeView;
import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityRoles;
import com.pte.shared.audit.AuditLogChangeWriter;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.constant.SharedConstants;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Authoring lifecycle for manually curated exam blueprints. */
@Service
public class BlueprintService {

    private final ExamBlueprintRepository blueprintRepository;
    private final AssessmentAccessPolicy accessPolicy;
    private final ItembankService itembankService;
    private final ExamDefinitionService examDefinitionService;
    private final SnapshotPublishService snapshotPublishService;
    private final AuditLogService auditLogService;
    private final AuditLogChangeWriter changeWriter;

    @Autowired
    public BlueprintService(ExamBlueprintRepository blueprintRepository, AssessmentAccessPolicy accessPolicy,
            ItembankService itembankService, ExamDefinitionService examDefinitionService,
            SnapshotPublishService snapshotPublishService, AuditLogService auditLogService,
            AuditLogChangeWriter changeWriter) {
        this.changeWriter = changeWriter;
        this.blueprintRepository = blueprintRepository;
        this.accessPolicy = accessPolicy;
        this.itembankService = itembankService;
        this.examDefinitionService = examDefinitionService;
        this.snapshotPublishService = snapshotPublishService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public BlueprintResponse create(CreateBlueprintRequest request, CurrentUser caller) {
        requireAuthor(caller);
        ExamBlueprint blueprint = new ExamBlueprint();
        blueprint.setName(request.name().trim());
        blueprint.setTenantId(caller.tenantId());
        blueprint.setAuthorUserPublicId(caller.userId());
        replaceItems(blueprint, request.items(), Boolean.TRUE.equals(request.preserveOrder()));
        BlueprintResponse response = BlueprintMapper.toResponse(blueprintRepository.save(blueprint));
        BlueprintAuditState.write(changeWriter, auditLogService, caller, AssessmentConstants.AUDIT_CREATED, blueprint,
                "Created blueprint draft", null);
        return response;
    }

    @Transactional
    public BlueprintResponse update(UUID publicId, CreateBlueprintRequest request, CurrentUser caller) {
        ExamBlueprint blueprint = loadWritable(publicId, caller);
        requireStatus(blueprint, BlueprintStatus.DRAFT);
        checkVersion(blueprint, request.version());
        BlueprintAuditState before = BlueprintAuditState.of(blueprint);
        blueprint.setName(request.name().trim());
        replaceItems(blueprint, request.items(), Boolean.TRUE.equals(request.preserveOrder()));
        blueprint.setRejectionReason(null);
        BlueprintAuditState.write(changeWriter, auditLogService, caller, AssessmentConstants.AUDIT_UPDATED, blueprint,
                "Updated blueprint draft", before);
        return BlueprintMapper.toResponse(blueprint);
    }

    @Transactional
    public BlueprintResponse submitApproval(UUID publicId, CurrentUser caller) {
        ExamBlueprint blueprint = loadWritable(publicId, caller);
        requireStatus(blueprint, BlueprintStatus.DRAFT);
        validateItems(blueprint);
        blueprint.setRejectionReason(null);
        blueprint.setStatus(BlueprintStatus.PENDING_APPROVAL);
        audit(caller, AssessmentConstants.AUDIT_SUBMITTED, blueprint, "Submitted blueprint for approval");
        return BlueprintMapper.toResponse(blueprint);
    }

    @Transactional
    public SnapshotResponse approve(UUID publicId, CurrentUser caller) {
        ExamBlueprint blueprint = blueprintRepository.findWithItemsByPublicId(publicId)
                .orElseThrow(BlueprintNotFoundException::new);
        requireReview(caller, blueprint);
        requireStatus(blueprint, BlueprintStatus.PENDING_APPROVAL);
        validateItems(blueprint);
        SnapshotResponse response = snapshotPublishService.publish(publicId, caller);
        audit(caller, AssessmentConstants.AUDIT_APPROVED, blueprint, "Approved blueprint and published snapshot");
        return response;
    }

    @Transactional
    public BlueprintResponse reject(UUID publicId, RejectBlueprintRequest request, CurrentUser caller) {
        ExamBlueprint blueprint = blueprintRepository.findWithItemsByPublicId(publicId)
                .orElseThrow(BlueprintNotFoundException::new);
        requireReview(caller, blueprint);
        requireStatus(blueprint, BlueprintStatus.PENDING_APPROVAL);
        blueprint.setStatus(BlueprintStatus.DRAFT);
        blueprint.setRejectionReason(request.reason().trim());
        audit(caller, AssessmentConstants.AUDIT_REJECTED, blueprint, "Rejected blueprint: " + blueprint.getRejectionReason());
        return BlueprintMapper.toResponse(blueprint);
    }

    @Transactional(readOnly = true)
    public BlueprintResponse get(UUID publicId, CurrentUser caller) {
        ExamBlueprint blueprint = blueprintRepository.findWithItemsByPublicId(publicId)
                .orElseThrow(BlueprintNotFoundException::new);
        if (!accessPolicy.canRead(blueprint.getTenantId(), blueprint.getTenantId() == null, caller)) {
            throw new BlueprintNotFoundException();
        }
        return BlueprintMapper.toResponse(blueprint);
    }

    @Transactional(readOnly = true)
    public List<BlueprintResponse> list(CurrentUser caller) {
        List<ExamBlueprint> blueprints = caller.isPlatformUser()
                ? blueprintRepository.findByTenantIdIsNull()
                : blueprintRepository.findByTenantId(caller.tenantId());
        return blueprints.stream().map(BlueprintMapper::toResponse).toList();
    }

    private ExamBlueprint loadWritable(UUID publicId, CurrentUser caller) {
        requireAuthor(caller);
        ExamBlueprint blueprint = blueprintRepository.findWithItemsByPublicId(publicId)
                .orElseThrow(BlueprintNotFoundException::new);
        if (!accessPolicy.canRead(blueprint.getTenantId(), blueprint.getTenantId() == null, caller)) {
            throw new BlueprintNotFoundException();
        }
        if (!accessPolicy.canModifyDraft(caller, blueprint.getAuthorUserPublicId())) {
            throw new BlueprintNotFoundException();
        }
        return blueprint;
    }

    private void requireAuthor(CurrentUser caller) {
        if (!accessPolicy.canAuthor(caller)) {
            deny(caller, null, AssessmentConstants.ACADEMIC_DRAFT_WRITE_REQUIRED);
        }
    }

    private void requireReview(CurrentUser caller, ExamBlueprint blueprint) {
        if (accessPolicy.canApprove(caller, blueprint.getAuthorUserPublicId())) {
            return;
        }
        if (caller != null && caller.hasRole(SecurityRoles.ACADEMIC_MANAGER)
                && blueprint.getAuthorUserPublicId() != null
                && blueprint.getAuthorUserPublicId().equals(caller.userId())) {
            deny(caller, blueprint.getPublicId(), AssessmentConstants.ACADEMIC_SELF_APPROVAL_FORBIDDEN);
        }
        deny(caller, blueprint.getPublicId(), AssessmentConstants.ACADEMIC_REVIEW_REQUIRED);
    }

    private void audit(CurrentUser caller, String action, ExamBlueprint blueprint, String summary) {
        if (auditLogService == null || caller == null || blueprint == null) {
            return;
        }
        auditLogService.record(caller, AssessmentConstants.AUDIT_AGGREGATE_BLUEPRINT,
                String.valueOf(blueprint.getPublicId()), action,
                summary.length() <= 500 ? summary : summary.substring(0, 500));
    }

    private void deny(CurrentUser caller, UUID aggregateId, String message) {
        if (auditLogService != null && caller != null) {
            auditLogService.recordFailure(caller, AssessmentConstants.AUDIT_AGGREGATE_BLUEPRINT,
                    aggregateId == null ? "unknown" : aggregateId.toString(),
                    SharedConstants.AUDIT_AUTHORIZATION_DENIED, message);
        }
        throw new AccessDeniedException(message);
    }

    private void requireStatus(ExamBlueprint blueprint, BlueprintStatus expected) {
        if (blueprint.getStatus() != expected) {
            throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_STATUS_INVALID);
        }
    }

    private void checkVersion(ExamBlueprint blueprint, Long expectedVersion) {
        if (expectedVersion != null && expectedVersion.longValue() != blueprint.getVersion()) {
            throw new BlueprintVersionConflictException();
        }
    }

    private void replaceItems(ExamBlueprint blueprint, List<BlueprintItemRequest> requestedItems,
            boolean preserveOrder) {
        ExamDefinitionResponse template = examDefinitionService.getActive();
        Map<String, ExamDefinitionItemResponse> templateByTaskType = new HashMap<>();
        template.items().forEach(item -> templateByTaskType.put(
                TaskTypeCodeCompatibility.normalizeTaskTypeKey(
                        item.taskTypeKey() == null ? item.taskType() : item.taskTypeKey()), item));
        Set<UUID> seen = new HashSet<>();
        List<SortableItem> normalized = new ArrayList<>();

        for (int inputIndex = 0; inputIndex < requestedItems.size(); inputIndex++) {
            BlueprintItemRequest requested = requestedItems.get(inputIndex);
            if (!seen.add(requested.questionPublicId())) {
                throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_DUPLICATE_QUESTION);
            }
            QuestionFreezeView question = itembankService.freeze(requested.questionPublicId());
            String taskTypeKey = TaskTypeCodeCompatibility.normalizeTaskTypeKey(
                    question.taskTypeKey() == null && question.pteTaskType() != null
                            ? question.pteTaskType().name() : question.taskTypeKey());
            ExamDefinitionItemResponse templateItem = templateByTaskType.get(taskTypeKey);
            if (templateItem == null) {
                throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_ITEM_INVALID);
            }
            PteSection section = parseSection(templateItem.section());
            if (requested.section() != null && !requested.section().isBlank()
                    && !section.name().equals(requested.section())) {
                throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_ITEM_INVALID);
            }
            normalized.add(new SortableItem(requested.questionPublicId(), section,
                    TemplateTaskOrder.sequenceInSection(section, taskTypeKey, templateItem.sequence()),
                    requested.orderIndex() == null ? inputIndex : requested.orderIndex(), inputIndex));
        }

        if (preserveOrder) {
            normalized.sort(Comparator.comparingInt(SortableItem::requestedOrder)
                    .thenComparingInt(SortableItem::inputIndex));
        } else {
            normalized.sort(Comparator.comparingInt((SortableItem item) -> AssessmentConstants.EXAM_SECTION_ORDER.indexOf(item.section()))
                    .thenComparingInt(SortableItem::templateSequence)
                    .thenComparingInt(SortableItem::requestedOrder)
                    .thenComparingInt(SortableItem::inputIndex));
        }

        blueprint.getItems().clear();
        for (int orderIndex = 0; orderIndex < normalized.size(); orderIndex++) {
            SortableItem source = normalized.get(orderIndex);
            BlueprintItem item = new BlueprintItem();
            item.setQuestionPublicId(source.questionPublicId());
            item.setSection(source.section());
            item.setOrderIndex(orderIndex);
            blueprint.addItem(item);
        }
    }

    private void validateItems(ExamBlueprint blueprint) {
        if (blueprint.getItems().isEmpty()) {
            throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_ITEMS_REQUIRED);
        }
        Map<String, Integer> counts = new HashMap<>();
        blueprint.getItems().forEach(item -> {
            QuestionFreezeView question = itembankService.freeze(item.getQuestionPublicId());
            String taskTypeKey = TaskTypeCodeCompatibility.normalizeTaskTypeKey(
                    question.taskTypeKey() == null && question.pteTaskType() != null
                            ? question.pteTaskType().name() : question.taskTypeKey());
            counts.merge(taskTypeKey, 1, Integer::sum);
        });
        ExamDefinitionResponse template = examDefinitionService.getActive();
        for (ExamDefinitionItemResponse templateItem : template.items()) {
            String taskTypeKey = TaskTypeCodeCompatibility.normalizeTaskTypeKey(
                    templateItem.taskTypeKey() == null ? templateItem.taskType() : templateItem.taskTypeKey());
            int count = counts.getOrDefault(taskTypeKey, 0);
            if (count < templateItem.minCount() || count > templateItem.maxCount()) {
                throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_TEMPLATE_COMPLIANCE_INVALID);
            }
        }
    }

    private PteSection parseSection(String value) {
        try {
            return PteSection.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw new BlueprintValidationException(AssessmentConstants.BLUEPRINT_ITEM_INVALID);
        }
    }

    private record SortableItem(UUID questionPublicId, PteSection section, int templateSequence,
            int requestedOrder, int inputIndex) {
    }
}
