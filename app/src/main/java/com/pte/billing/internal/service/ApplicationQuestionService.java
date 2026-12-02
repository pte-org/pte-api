package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.dto.request.application.ApplicationQuestionMoveRequest.Direction;
import com.pte.billing.internal.dto.request.application.ApplicationQuestionRequest;
import com.pte.billing.internal.dto.response.ApplicationQuestionResponse;
import com.pte.billing.internal.dto.response.PublicApplicationQuestionResponse;
import com.pte.billing.internal.exception.application.ApplicationQuestionInvalidException;
import com.pte.billing.internal.exception.application.ApplicationQuestionLimitException;
import com.pte.billing.internal.exception.application.ApplicationQuestionNotFoundException;
import com.pte.billing.internal.repository.ApplicationQuestionRepository;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The screening questions of the public organization application. Platform admins manage them; the public form
 * reads the active ones. Deleting is soft, and past applications are unaffected because each keeps its own snapshot.
 */
@Service
public class ApplicationQuestionService {

    private final ApplicationQuestionRepository questionRepository;
    private final AuditLogService auditLogService;

    public ApplicationQuestionService(ApplicationQuestionRepository questionRepository,
            AuditLogService auditLogService) {
        this.questionRepository = questionRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<ApplicationQuestionResponse> list() {
        return questionRepository.findAllByDeletedFalseOrderBySortOrderAscIdAsc().stream()
                .map(ApplicationQuestionService::toResponse)
                .toList();
    }

    /** What the public form renders, in display order. */
    @Transactional(readOnly = true)
    public List<PublicApplicationQuestionResponse> listActive() {
        return activeQuestions().stream()
                .map(question -> new PublicApplicationQuestionResponse(question.getPublicId(),
                        question.getPromptVi(), question.getPromptEn(), question.getQuestionType(),
                        question.getMinValue(), question.getMaxValue(), question.isRequired()))
                .toList();
    }

    /** The active questions as entities, for the submit path that validates answers against them. */
    @Transactional(readOnly = true)
    public List<ApplicationQuestion> activeQuestions() {
        return questionRepository.findAllByDeletedFalseAndActiveTrueOrderBySortOrderAscIdAsc();
    }

    @Transactional
    public ApplicationQuestionResponse create(ApplicationQuestionRequest request, CurrentUser caller) {
        validateRange(request);
        if (request.active()) {
            requireRoomForActive();
        }
        ApplicationQuestion question = new ApplicationQuestion();
        apply(question, request);
        question.setSortOrder(nextSortOrder());
        ApplicationQuestion saved = questionRepository.save(question);
        audit(caller, saved, BillingConstants.AUDIT_APPLICATION_QUESTION_CREATE,
                BillingConstants.APPLICATION_QUESTION_CREATED_SUMMARY);
        return toResponse(saved);
    }

    @Transactional
    public ApplicationQuestionResponse update(UUID publicId, ApplicationQuestionRequest request, CurrentUser caller) {
        validateRange(request);
        ApplicationQuestion question = find(publicId);
        if (request.active() && !question.isActive()) {
            requireRoomForActive();
        }
        apply(question, request);
        ApplicationQuestion saved = questionRepository.save(question);
        audit(caller, saved, BillingConstants.AUDIT_APPLICATION_QUESTION_UPDATE,
                BillingConstants.APPLICATION_QUESTION_UPDATED_SUMMARY);
        return toResponse(saved);
    }

    /** Swaps the question with its neighbour; at either end the order stays as it is. Returns the whole list. */
    @Transactional
    public List<ApplicationQuestionResponse> move(UUID publicId, Direction direction, CurrentUser caller) {
        List<ApplicationQuestion> ordered = questionRepository.findAllByDeletedFalseOrderBySortOrderAscIdAsc();
        int index = indexOf(ordered, publicId);
        int neighbour = direction == Direction.UP ? index - 1 : index + 1;
        if (neighbour < 0 || neighbour >= ordered.size()) {
            return ordered.stream().map(ApplicationQuestionService::toResponse).toList();
        }
        // Positions are renumbered first so two questions that share a sort order still swap visibly.
        for (int position = 0; position < ordered.size(); position++) {
            ordered.get(position).setSortOrder(position + 1);
        }
        ApplicationQuestion moved = ordered.get(index);
        ApplicationQuestion other = ordered.get(neighbour);
        int movedOrder = moved.getSortOrder();
        moved.setSortOrder(other.getSortOrder());
        other.setSortOrder(movedOrder);
        questionRepository.saveAll(ordered);
        audit(caller, moved, BillingConstants.AUDIT_APPLICATION_QUESTION_MOVE,
                BillingConstants.APPLICATION_QUESTION_MOVED_SUMMARY);
        return ordered.stream()
                .sorted(java.util.Comparator.comparingInt(ApplicationQuestion::getSortOrder))
                .map(ApplicationQuestionService::toResponse)
                .toList();
    }

    @Transactional
    public void delete(UUID publicId, CurrentUser caller) {
        ApplicationQuestion question = find(publicId);
        question.setDeleted(true);
        question.setActive(false);
        questionRepository.save(question);
        audit(caller, question, BillingConstants.AUDIT_APPLICATION_QUESTION_DELETE,
                BillingConstants.APPLICATION_QUESTION_DELETED_SUMMARY);
    }

    private ApplicationQuestion find(UUID publicId) {
        return questionRepository.findByPublicIdAndDeletedFalse(publicId)
                .orElseThrow(ApplicationQuestionNotFoundException::new);
    }

    private static int indexOf(List<ApplicationQuestion> ordered, UUID publicId) {
        for (int index = 0; index < ordered.size(); index++) {
            if (ordered.get(index).getPublicId().equals(publicId)) {
                return index;
            }
        }
        throw new ApplicationQuestionNotFoundException();
    }

    private int nextSortOrder() {
        return questionRepository.findAllByDeletedFalseOrderBySortOrderAscIdAsc().stream()
                .mapToInt(ApplicationQuestion::getSortOrder)
                .max()
                .orElse(0) + 1;
    }

    private void requireRoomForActive() {
        if (questionRepository.countByDeletedFalseAndActiveTrue() >= BillingConstants.MAX_ACTIVE_APPLICATION_QUESTIONS) {
            throw new ApplicationQuestionLimitException();
        }
    }

    private static void validateRange(ApplicationQuestionRequest request) {
        boolean hasRange = request.minValue() != null || request.maxValue() != null;
        if (hasRange && request.questionType() != ApplicationQuestionType.NUMBER) {
            throw new ApplicationQuestionInvalidException(BillingConstants.APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE);
        }
        if (request.minValue() != null && request.maxValue() != null && request.minValue() > request.maxValue()) {
            throw new ApplicationQuestionInvalidException(BillingConstants.APPLICATION_QUESTION_RANGE_MESSAGE);
        }
    }

    private static void apply(ApplicationQuestion question, ApplicationQuestionRequest request) {
        question.setPromptVi(request.promptVi().trim());
        question.setPromptEn(request.promptEn().trim());
        question.setQuestionType(request.questionType());
        question.setMinValue(request.minValue());
        question.setMaxValue(request.maxValue());
        question.setRequired(request.required());
        question.setActive(request.active());
    }

    private void audit(CurrentUser caller, ApplicationQuestion question, String action, String summary) {
        auditLogService.record(caller, BillingConstants.APPLICATION_QUESTION_AGGREGATE,
                String.valueOf(question.getPublicId()), action, summary);
    }

    static ApplicationQuestionResponse toResponse(ApplicationQuestion question) {
        return new ApplicationQuestionResponse(question.getPublicId(), question.getPromptVi(), question.getPromptEn(),
                question.getQuestionType(), question.getMinValue(), question.getMaxValue(), question.isRequired(),
                question.isActive(), question.getSortOrder());
    }
}
