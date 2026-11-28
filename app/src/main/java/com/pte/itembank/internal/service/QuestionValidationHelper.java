package com.pte.itembank.internal.service;

import com.pte.itembank.domain.Question;
import com.pte.itembank.domain.QuestionOption;
import com.pte.itembank.domain.QuestionType;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.internal.constant.ItembankConstants;
import com.pte.itembank.internal.exception.QuestionValidationException;
import com.pte.itembank.QuestionTypeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Set;

/**
 * Task-type-aware required-field validation. In production the requirements are
 * loaded from the persisted question-type catalog; the enum flags are retained
 * only as a compatibility fallback for focused unit tests that construct this
 * helper without Spring.
 */
@Component
public class QuestionValidationHelper {

    private final QuestionTypeService questionTypeService;

    @Autowired
    public QuestionValidationHelper(QuestionTypeService questionTypeService) {
        this.questionTypeService = questionTypeService;
    }

    public void validate(Question question) {
        PteTaskType type = question.getPteTaskType();
        QuestionType definition = definitionFor(question);
        boolean requiresAudioPrompt = definition == null ? type != null && type.requiresAudioPrompt() : definition.isRequiresAudioPrompt();
        boolean requiresImagePrompt = definition == null ? type != null && type.requiresImagePrompt() : definition.isRequiresImagePrompt();
        boolean requiresPromptText = definition == null ? type != null && type.requiresPromptText() : definition.isRequiresPromptText();
        boolean requiresReferenceAnswer = definition == null ? type != null && type.requiresReferenceAnswer() : definition.isRequiresReferenceAnswer();
        boolean requiresWordCount = definition == null ? type != null && type.requiresWordCount() : definition.isRequiresWordCount();

        // Word limits are counts: never negative, and a minimum above the maximum could never be met by a learner.
        Integer minWords = question.getMinWordCount();
        Integer maxWords = question.getMaxWordCount();
        if ((minWords != null && minWords < 0) || (maxWords != null && maxWords < 0)
                || (minWords != null && maxWords != null && minWords > maxWords)) {
            throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
        }

        if (requiresAudioPrompt && question.getAudioPromptRef() == null) {
            throw new QuestionValidationException(ItembankConstants.AUDIO_PROMPT_REQUIRED);
        }
        if (requiresImagePrompt && question.getImagePromptRef() == null) {
            throw new QuestionValidationException(ItembankConstants.IMAGE_PROMPT_REQUIRED);
        }
        if (requiresPromptText && !StringUtils.hasText(question.getPromptText())) {
            throw new QuestionValidationException(ItembankConstants.PROMPT_TEXT_REQUIRED);
        }
        if (requiresWordCount && (question.getMinWordCount() == null || question.getMaxWordCount() == null)) {
            throw new QuestionValidationException(ItembankConstants.WORD_COUNT_REQUIRED);
        }
        validateAnswers(question, type, definition);
        if (requiresReferenceAnswer && !StringUtils.hasText(question.getReferenceAnswerText())) {
            throw new QuestionValidationException(ItembankConstants.REFERENCE_ANSWER_REQUIRED);
        }
    }

    /** The catalog key of the question's task type; the enum name is the fallback for questions without one. */
    private static String taskKey(Question question) {
        PteTaskType type = question.getPteTaskType();
        return question.getTaskTypeKey() == null && type != null ? type.name() : question.getTaskTypeKey();
    }

    private void validateAnswers(Question question, PteTaskType type, QuestionType definition) {
        boolean requiresOptions = definition == null ? type != null && type.requiresOptions() : definition.isRequiresOptions();
        boolean requiresCorrectAnswer = definition == null ? type != null && type.requiresCorrectAnswer() : definition.isRequiresCorrectAnswer();
        boolean requiresSingleCorrectOption = definition == null
                ? type == PteTaskType.MC_READING_SINGLE || type == PteTaskType.MC_LISTENING_SINGLE
                : definition.isRequiresSingleCorrectOption();

        if (requiresOptions) {
            if (question.getOptions().isEmpty()) {
                throw new QuestionValidationException(ItembankConstants.OPTIONS_REQUIRED);
            }
            Set<Integer> orderIndexes = new HashSet<>();
            for (QuestionOption option : question.getOptions()) {
                if (option.getOrderIndex() < 0 || !orderIndexes.add(option.getOrderIndex())
                        || (option.getBlankIndex() != null && option.getBlankIndex() < 0)
                        || (option.getCorrectGapIndex() != null && option.getCorrectGapIndex() < 0)
                        || (option.getBlankIndex() != null && option.getCorrectGapIndex() != null)) {
                    throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
                }
            }
            if (requiresCorrectAnswer
                    && question.getOptions().stream().noneMatch(QuestionOption::isCorrect)) {
                throw new QuestionValidationException(ItembankConstants.CORRECT_OPTION_REQUIRED);
            }
            if (requiresSingleCorrectOption
                    && question.getOptions().stream().filter(QuestionOption::isCorrect).count() != 1) {
                throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
            }
            // Phase 02 (RF-08): Validate option/blank counts for authored questions (same as AI validators)
            validateOptionAndBlankCounts(question, type);
        } else if (requiresCorrectAnswer && !StringUtils.hasText(question.getCorrectAnswerText())) {
            throw new QuestionValidationException(ItembankConstants.CORRECT_ANSWER_REQUIRED);
        }
        // Text keys are read by the automatic scorers, so a key in the wrong shape could never be scored.
        if (!requiresOptions && StringUtils.hasText(question.getCorrectAnswerText())
                && !CorrectAnswerFormat.isValid(taskKey(question), question.getCorrectAnswerText())) {
            throw new QuestionValidationException(ItembankConstants.INVALID_CORRECT_ANSWER_FORMAT);
        }
    }

    /** Phase 02 (RF-08): Option/blank count rules for authored questions match the AI generation validators. */
    private void validateOptionAndBlankCounts(Question question, PteTaskType type) {
        if (type == null) return;

        switch (type) {
            case MC_READING_SINGLE, MC_LISTENING_SINGLE -> {
                int optionCount = question.getOptions().size();
                if (optionCount < 4 || optionCount > 5) {
                    throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
                }
            }
            case MC_READING_MULTIPLE, MC_LISTENING_MULTIPLE -> {
                int optionCount = question.getOptions().size();
                if (optionCount < 5 || optionCount > 7) {
                    throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
                }
                long correctCount = question.getOptions().stream().filter(QuestionOption::isCorrect).count();
                if (correctCount < 2 || correctCount > 3) {
                    throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
                }
            }
            case FILL_IN_THE_BLANKS_DROPDOWN -> validateDropdownBlanks(question);
            case FILL_IN_THE_BLANKS_DRAG_AND_DROP -> validateDragDropGaps(question);
            default -> {
                // Other task types have no specific count rules
            }
        }
    }

    private void validateDropdownBlanks(Question question) {
        int blankCount = (int) question.getOptions().stream()
                .map(QuestionOption::getBlankIndex)
                .filter(idx -> idx != null)
                .distinct()
                .count();
        if (blankCount < 4 || blankCount > 6) {
            throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
        }

        // Each blank must have 1 answer + at least 3 distractors
        for (int blankIdx = 0; blankIdx < blankCount; blankIdx++) {
            int finalBlankIdx = blankIdx;
            long answerCount = question.getOptions().stream()
                    .filter(opt -> finalBlankIdx == opt.getBlankIndex() && opt.isCorrect())
                    .count();
            long distractorCount = question.getOptions().stream()
                    .filter(opt -> finalBlankIdx == opt.getBlankIndex() && !opt.isCorrect())
                    .count();
            if (answerCount != 1 || distractorCount < 3) {
                throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
            }
        }
    }

    private void validateDragDropGaps(Question question) {
        long gapCount = question.getOptions().stream()
                .map(QuestionOption::getCorrectGapIndex)
                .filter(idx -> idx != null)
                .distinct()
                .count();
        if (gapCount < 3 || gapCount > 5) {
            throw new QuestionValidationException(ItembankConstants.INVALID_QUESTION_FIELDS);
        }
    }

    private QuestionType definitionFor(Question question) {
        PteTaskType type = question.getPteTaskType();
        if (questionTypeService == null) {
            if (type == null) throw new QuestionValidationException(ItembankConstants.UNKNOWN_TASK_TYPE);
            return null;
        }
        String key = taskKey(question);
        if (key == null) {
            throw new QuestionValidationException(ItembankConstants.UNKNOWN_TASK_TYPE);
        }
        return questionTypeService.findDefinitionByCode(key)
                .orElseThrow(() -> new QuestionValidationException(ItembankConstants.UNKNOWN_TASK_TYPE));
    }
}
