package com.pte.scoring;

import java.util.UUID;

/**
 * One practice answer plus the authored content the exam passes to its scorers.
 * {@code payload} uses the exam shape: a media id for audio, raw text for
 * writing, a comma-separated selection for objective types. {@code optionsJson}
 * is the frozen option snapshot objective scoring reads. {@code toString} names
 * the task type only so the answer never reaches a log line. {@code feedbackLanguage} ("vi" or "en") is the
 * language the student asked for the feedback in; null leaves it to the scoring prompt.
 * {@code rubricVersionPublicId} is the rubric version the answer's session pinned when it started; null scores
 * with the ACTIVE version.
 */
public record PracticeScoringRequest(String taskType, String payload, String promptText,
        String referenceAnswerText, String correctAnswerText, UUID imagePromptRef, Integer minWordCount,
        Integer maxWordCount, String optionsJson, UUID tenantId, String feedbackLanguage,
        UUID rubricVersionPublicId) {

    /** A request scored with the ACTIVE rubric version. */
    public PracticeScoringRequest(String taskType, String payload, String promptText, String referenceAnswerText,
            String correctAnswerText, UUID imagePromptRef, Integer minWordCount, Integer maxWordCount,
            String optionsJson, UUID tenantId, String feedbackLanguage) {
        this(taskType, payload, promptText, referenceAnswerText, correctAnswerText, imagePromptRef, minWordCount,
                maxWordCount, optionsJson, tenantId, feedbackLanguage, null);
    }

    /** A request whose feedback language is left to the scoring prompt. */
    public PracticeScoringRequest(String taskType, String payload, String promptText, String referenceAnswerText,
            String correctAnswerText, UUID imagePromptRef, Integer minWordCount, Integer maxWordCount,
            String optionsJson, UUID tenantId) {
        this(taskType, payload, promptText, referenceAnswerText, correctAnswerText, imagePromptRef, minWordCount,
                maxWordCount, optionsJson, tenantId, null, null);
    }

    @Override
    public String toString() {
        return "PracticeScoringRequest[taskType=" + taskType + "]";
    }
}
