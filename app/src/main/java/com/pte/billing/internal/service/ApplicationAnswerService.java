package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.dto.ApplicationQuestionOption;
import com.pte.billing.internal.dto.request.application.ApplicationAnswerRequest;
import com.pte.billing.internal.dto.response.ApplicationAnswerResponse;
import com.pte.billing.internal.exception.application.ApplicationAnswerInvalidException;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Checks the answers of a public application against the active questions and turns them into the snapshot stored
 * with the application: every active question, as it reads now, with the answer given (or null when skipped).
 */
@Service
public class ApplicationAnswerService {

    private static final Logger LOG = LoggerFactory.getLogger(ApplicationAnswerService.class);
    private static final TypeReference<List<StoredApplicationAnswer>> SNAPSHOT_TYPE = new TypeReference<>() {
    };

    private final ApplicationQuestionService questionService;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public ApplicationAnswerService(ApplicationQuestionService questionService, JsonMapper jsonMapper, Clock clock) {
        this.questionService = questionService;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /**
     * Validates the answers and returns the JSON snapshot to store, or null when no question is active (nothing to
     * ask, nothing to keep).
     *
     * @throws ApplicationAnswerInvalidException for the first answer that is missing or invalid
     */
    public String snapshot(List<ApplicationAnswerRequest> answers) {
        List<ApplicationQuestion> questions = questionService.activeQuestions();
        Map<UUID, ApplicationQuestion> byId = new HashMap<>();
        questions.forEach(question -> byId.put(question.getPublicId(), question));
        Map<UUID, String> given = new HashMap<>();
        for (ApplicationAnswerRequest answer : answers == null ? List.<ApplicationAnswerRequest>of() : answers) {
            if (!byId.containsKey(answer.questionId())) {
                throw new ApplicationAnswerInvalidException(answer.questionId(),
                        ApplicationQuestionConstants.ANSWER_REASON_UNKNOWN_QUESTION);
            }
            given.putIfAbsent(answer.questionId(), answer.answer() == null ? "" : answer.answer().trim());
        }
        List<StoredApplicationAnswer> stored = new ArrayList<>();
        for (ApplicationQuestion question : questions) {
            String value = given.getOrDefault(question.getPublicId(), "");
            ApplicationQuestionOption chosen = null;
            if (value.isEmpty()) {
                if (question.isRequired()) {
                    throw new ApplicationAnswerInvalidException(question.getPublicId(),
                            ApplicationQuestionConstants.ANSWER_REASON_REQUIRED);
                }
                value = null;
            } else if (question.getQuestionType() == ApplicationQuestionType.SINGLE_CHOICE) {
                chosen = chosenOption(question, value);
            } else {
                check(question, value);
            }
            stored.add(new StoredApplicationAnswer(question.getPublicId(), question.getPromptVi(),
                    question.getPromptEn(), question.getQuestionType(), question.isRequired(), value,
                    chosen == null ? null : chosen.labelVi(), chosen == null ? null : chosen.labelEn()));
        }
        return stored.isEmpty() ? null : jsonMapper.writeValueAsString(stored);
    }

    /**
     * Reads a stored snapshot back. Applications submitted before answers existed have none, and an unreadable
     * snapshot is logged and shown as none rather than failing the whole application view.
     */
    public List<ApplicationAnswerResponse> parse(String snapshotJson) {
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(snapshotJson, SNAPSHOT_TYPE).stream()
                    .map(item -> new ApplicationAnswerResponse(item.questionId(), item.promptVi(), item.promptEn(),
                            item.questionType(), item.required(), item.answer(), item.answerLabelVi(),
                            item.answerLabelEn()))
                    .toList();
        } catch (JacksonException ex) {
            LOG.warn("Stored application answers could not be read", ex);
            return List.of();
        }
    }

    private void check(ApplicationQuestion question, String value) {
        UUID id = question.getPublicId();
        switch (question.getQuestionType()) {
            case TEXT -> requireMaxLength(id, value, ApplicationQuestionConstants.ANSWER_TEXT_MAX);
            case LONG_TEXT -> requireMaxLength(id, value, ApplicationQuestionConstants.ANSWER_LONG_TEXT_MAX);
            case NUMBER -> checkNumber(question, value);
            case YEAR -> checkYear(id, value);
            case URL -> checkUrl(id, value);
            case SINGLE_CHOICE -> chosenOption(question, value);
        }
    }

    /** The option the applicant picked; only a value that is one of the question's own options is accepted. */
    private ApplicationQuestionOption chosenOption(ApplicationQuestion question, String value) {
        return questionService.optionsOf(question).stream()
                .filter(option -> option.value().equals(value))
                .findFirst()
                .orElseThrow(() -> new ApplicationAnswerInvalidException(question.getPublicId(),
                        ApplicationQuestionConstants.ANSWER_REASON_INVALID_CHOICE));
    }

    private static void requireMaxLength(UUID id, String value, int max) {
        if (value.length() > max) {
            throw new ApplicationAnswerInvalidException(id, ApplicationQuestionConstants.ANSWER_REASON_TOO_LONG);
        }
    }

    private static void checkNumber(ApplicationQuestion question, String value) {
        long number = parseWholeNumber(question.getPublicId(), value, ApplicationQuestionConstants.ANSWER_REASON_NOT_A_NUMBER);
        boolean belowMin = question.getMinValue() != null && number < question.getMinValue();
        boolean aboveMax = question.getMaxValue() != null && number > question.getMaxValue();
        if (belowMin || aboveMax) {
            throw new ApplicationAnswerInvalidException(question.getPublicId(),
                    ApplicationQuestionConstants.ANSWER_REASON_OUT_OF_RANGE);
        }
    }

    private void checkYear(UUID id, String value) {
        long year = parseWholeNumber(id, value, ApplicationQuestionConstants.ANSWER_REASON_INVALID_YEAR);
        // Vietnam's calendar: an applicant there is already in the new year while UTC is still in the old one.
        Clock contractClock = clock.withZone(BillingConstants.CONTRACT_ZONE);
        if (year < ApplicationQuestionConstants.ANSWER_MIN_YEAR || year > Year.now(contractClock).getValue()) {
            throw new ApplicationAnswerInvalidException(id, ApplicationQuestionConstants.ANSWER_REASON_INVALID_YEAR);
        }
    }

    /** Digits only (a leading minus is allowed), short enough that it cannot overflow a long. */
    private static long parseWholeNumber(UUID id, String value, String reason) {
        if (!value.matches("-?\\d{1,12}")) {
            throw new ApplicationAnswerInvalidException(id, reason);
        }
        return Long.parseLong(value);
    }

    private static void checkUrl(UUID id, String value) {
        if (value.length() > ApplicationQuestionConstants.ANSWER_URL_MAX || value.chars().anyMatch(Character::isWhitespace)) {
            throw new ApplicationAnswerInvalidException(id, ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            boolean web = scheme.equals("http") || scheme.equals("https");
            if (!web || uri.getHost() == null || !uri.getHost().contains(".")) {
                throw new ApplicationAnswerInvalidException(id, ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
            }
        } catch (URISyntaxException ex) {
            throw new ApplicationAnswerInvalidException(id, ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        }
    }
}
