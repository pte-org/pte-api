package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.billing.internal.dto.ApplicationQuestionOption;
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The screening questions of the public organization application. Platform admins manage them; the public form
 * reads the active ones. Deleting is soft, and past applications are unaffected because each keeps its own snapshot.
 */
@Service
public class ApplicationQuestionService {

    private static final Logger LOG = LoggerFactory.getLogger(ApplicationQuestionService.class);
    private static final TypeReference<List<ApplicationQuestionOption>> OPTIONS_TYPE = new TypeReference<>() {
    };

    private final ApplicationQuestionRepository questionRepository;
    private final AuditLogService auditLogService;
    private final JsonMapper jsonMapper;

    public ApplicationQuestionService(ApplicationQuestionRepository questionRepository,
            AuditLogService auditLogService, JsonMapper jsonMapper) {
        this.questionRepository = questionRepository;
        this.auditLogService = auditLogService;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(readOnly = true)
    public List<ApplicationQuestionResponse> list() {
        return questionRepository.findAllByDeletedFalseOrderBySortOrderAscIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    /** What the public form renders, in display order. */
    @Transactional(readOnly = true)
    public List<PublicApplicationQuestionResponse> listActive() {
        return activeQuestions().stream()
                .map(question -> new PublicApplicationQuestionResponse(question.getPublicId(),
                        question.getPromptVi(), question.getPromptEn(), question.getQuestionType(),
                        question.getMinValue(), question.getMaxValue(), question.isRequired(), optionsOf(question)))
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
        String options = encodedOptions(request);
        List<ApplicationQuestion> live = questionRepository.lockAllLive();
        if (request.active()) {
            requireRoomForActive(live);
        }
        ApplicationQuestion question = new ApplicationQuestion();
        apply(question, request, options);
        question.setSortOrder(live.stream().mapToInt(ApplicationQuestion::getSortOrder).max().orElse(0) + 1);
        ApplicationQuestion saved = questionRepository.save(question);
        audit(caller, saved, ApplicationQuestionConstants.AUDIT_APPLICATION_QUESTION_CREATE,
                ApplicationQuestionConstants.APPLICATION_QUESTION_CREATED_SUMMARY);
        return toResponse(saved);
    }

    @Transactional
    public ApplicationQuestionResponse update(UUID publicId, ApplicationQuestionRequest request, CurrentUser caller) {
        validateRange(request);
        String options = encodedOptions(request);
        ApplicationQuestion question = find(publicId);
        if (request.active() && !question.isActive()) {
            requireRoomForActive(questionRepository.lockAllLive());
        }
        apply(question, request, options);
        ApplicationQuestion saved = questionRepository.save(question);
        audit(caller, saved, ApplicationQuestionConstants.AUDIT_APPLICATION_QUESTION_UPDATE,
                ApplicationQuestionConstants.APPLICATION_QUESTION_UPDATED_SUMMARY);
        return toResponse(saved);
    }

    /** Swaps the question with its neighbour; at either end the order stays as it is. Returns the whole list. */
    @Transactional
    public List<ApplicationQuestionResponse> move(UUID publicId, Direction direction, CurrentUser caller) {
        List<ApplicationQuestion> ordered = questionRepository.lockAllLive();
        int index = indexOf(ordered, publicId);
        int neighbour = direction == Direction.UP ? index - 1 : index + 1;
        if (neighbour < 0 || neighbour >= ordered.size()) {
            return ordered.stream().map(this::toResponse).toList();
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
        audit(caller, moved, ApplicationQuestionConstants.AUDIT_APPLICATION_QUESTION_MOVE,
                ApplicationQuestionConstants.APPLICATION_QUESTION_MOVED_SUMMARY);
        return ordered.stream()
                .sorted(java.util.Comparator.comparingInt(ApplicationQuestion::getSortOrder))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void delete(UUID publicId, CurrentUser caller) {
        ApplicationQuestion question = find(publicId);
        question.setDeleted(true);
        question.setActive(false);
        questionRepository.save(question);
        audit(caller, question, ApplicationQuestionConstants.AUDIT_APPLICATION_QUESTION_DELETE,
                ApplicationQuestionConstants.APPLICATION_QUESTION_DELETED_SUMMARY);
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

    private static void requireRoomForActive(List<ApplicationQuestion> live) {
        if (live.stream().filter(ApplicationQuestion::isActive).count()
                >= ApplicationQuestionConstants.MAX_ACTIVE_APPLICATION_QUESTIONS) {
            throw new ApplicationQuestionLimitException();
        }
    }

    private static void validateRange(ApplicationQuestionRequest request) {
        boolean hasRange = request.minValue() != null || request.maxValue() != null;
        if (hasRange && request.questionType() != ApplicationQuestionType.NUMBER) {
            throw new ApplicationQuestionInvalidException(ApplicationQuestionConstants.APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE);
        }
        if (request.minValue() != null && request.maxValue() != null && request.minValue() > request.maxValue()) {
            throw new ApplicationQuestionInvalidException(ApplicationQuestionConstants.APPLICATION_QUESTION_RANGE_MESSAGE);
        }
    }

    /**
     * The options of a single-choice question as stored JSON, or null for any other kind. Needs two to ten options,
     * each with a value that is unique within the question; a blank value is replaced by a generated one.
     */
    private String encodedOptions(ApplicationQuestionRequest request) {
        if (request.questionType() != ApplicationQuestionType.SINGLE_CHOICE) {
            return null;
        }
        List<ApplicationQuestionOption> given = request.options() == null ? List.of() : request.options();
        if (given.size() < ApplicationQuestionConstants.OPTIONS_MIN || given.size() > ApplicationQuestionConstants.OPTIONS_MAX) {
            throw new ApplicationQuestionInvalidException(ApplicationQuestionConstants.OPTIONS_COUNT_MESSAGE);
        }
        Set<String> values = new HashSet<>();
        List<ApplicationQuestionOption> cleaned = new ArrayList<>();
        for (ApplicationQuestionOption option : given) {
            String value = option.value() == null || option.value().isBlank()
                    ? "o" + UUID.randomUUID().toString().replace("-", "")
                            .substring(0, ApplicationQuestionConstants.OPTION_VALUE_GENERATED_LENGTH)
                    : option.value().trim();
            if (!values.add(value)) {
                throw new ApplicationQuestionInvalidException(ApplicationQuestionConstants.OPTION_DUPLICATE_MESSAGE);
            }
            cleaned.add(new ApplicationQuestionOption(value, option.labelVi().trim(), option.labelEn().trim()));
        }
        return jsonMapper.writeValueAsString(cleaned);
    }

    /** The options of a single-choice question; empty for any other kind, and for options that cannot be read. */
    public List<ApplicationQuestionOption> optionsOf(ApplicationQuestion question) {
        if (question.getQuestionType() != ApplicationQuestionType.SINGLE_CHOICE || question.getOptions() == null) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(question.getOptions(), OPTIONS_TYPE);
        } catch (JacksonException ex) {
            LOG.warn("Options of application question {} could not be read", question.getPublicId(), ex);
            return List.of();
        }
    }

    private static void apply(ApplicationQuestion question, ApplicationQuestionRequest request, String options) {
        question.setOptions(options);
        question.setPromptVi(request.promptVi().trim());
        question.setPromptEn(request.promptEn().trim());
        question.setQuestionType(request.questionType());
        question.setMinValue(request.minValue());
        question.setMaxValue(request.maxValue());
        question.setRequired(request.required());
        question.setActive(request.active());
    }

    private void audit(CurrentUser caller, ApplicationQuestion question, String action, String summary) {
        auditLogService.record(caller, ApplicationQuestionConstants.APPLICATION_QUESTION_AGGREGATE,
                String.valueOf(question.getPublicId()), action, summary);
    }

    ApplicationQuestionResponse toResponse(ApplicationQuestion question) {
        return new ApplicationQuestionResponse(question.getPublicId(), question.getPromptVi(), question.getPromptEn(),
                question.getQuestionType(), question.getMinValue(), question.getMaxValue(), question.isRequired(),
                question.isActive(), question.getSortOrder(), optionsOf(question));
    }
}
