package com.pte.scoring.internal.constant;

import java.util.Set;

/** Centralized codes/labels for scoring. */
public final class ScoringConstants {

    // Objective task types: rule-based, synchronous, no vendor call.
    public static final String TASK_TYPE_MC_READING_SINGLE = "MC_READING_SINGLE";
    public static final String TASK_TYPE_MC_READING_MULTIPLE = "MC_READING_MULTIPLE";
    public static final String TASK_TYPE_RE_ORDER_PARAGRAPHS = "RE_ORDER_PARAGRAPHS";
    public static final String TASK_TYPE_FILL_IN_THE_BLANKS_DRAG_AND_DROP = "FILL_IN_THE_BLANKS_DRAG_AND_DROP";
    public static final String TASK_TYPE_FILL_IN_THE_BLANKS_DROPDOWN = "FILL_IN_THE_BLANKS_DROPDOWN";

    // Listening payload-shape discriminators.
    public static final String TASK_TYPE_MC_LISTENING_SINGLE = "MC_LISTENING_SINGLE";
    public static final String TASK_TYPE_MC_LISTENING_MULTIPLE = "MC_LISTENING_MULTIPLE";
    public static final String TASK_TYPE_HIGHLIGHT_CORRECT_SUMMARY = "HIGHLIGHT_CORRECT_SUMMARY";
    public static final String TASK_TYPE_SELECT_MISSING_WORD = "SELECT_MISSING_WORD";
    public static final String TASK_TYPE_FILL_IN_THE_BLANKS_TYPE_IN = "FILL_IN_THE_BLANKS_TYPE_IN";
    public static final String TASK_TYPE_HIGHLIGHT_INCORRECT_WORDS = "HIGHLIGHT_INCORRECT_WORDS";
    public static final String TASK_TYPE_WRITE_FROM_DICTATION = "WRITE_FROM_DICTATION";

    // AI-scorable task types: routed to the RabbitMQ vendor work queue.
    public static final String TASK_TYPE_READ_ALOUD = "READ_ALOUD";
    public static final String TASK_TYPE_SUMMARIZE_WRITTEN_TEXT = "SUMMARIZE_WRITTEN_TEXT";
    public static final String TASK_TYPE_SUMMARIZE_SPOKEN_TEXT = "SUMMARIZE_SPOKEN_TEXT";
    public static final String TASK_TYPE_WRITE_ESSAY = "WRITE_ESSAY";

    // Speaking task types. Personal Introduction is unscored and intentionally
    // excluded from the AI route; the other seven resolve to AI_SPEECH via
    // the exam version item.
    public static final String TASK_TYPE_PERSONAL_INTRODUCTION = "PERSONAL_INTRODUCTION";
    public static final String TASK_TYPE_REPEAT_SENTENCE = "REPEAT_SENTENCE";
    public static final String TASK_TYPE_DESCRIBE_IMAGE = "DESCRIBE_IMAGE";
    public static final String TASK_TYPE_RE_TELL_LECTURE = "RE_TELL_LECTURE";
    public static final String TASK_TYPE_ANSWER_SHORT_QUESTION = "ANSWER_SHORT_QUESTION";
    public static final String TASK_TYPE_RESPOND_TO_A_SITUATION = "RESPOND_TO_A_SITUATION";
    public static final String TASK_TYPE_SUMMARIZE_GROUP_DISCUSSION = "SUMMARIZE_GROUP_DISCUSSION";

    // RabbitMQ: a vendor call is slow/unreliable and needs bounded retry + a
    // DLQ, unlike objective scoring's synchronous path. Genuine async external
    // I/O — RabbitMQ stays in scope for this (global constraint: AI scoring,
    // email, media work), unlike the cross-module sync this migration removes.
    public static final String AI_SCORING_EXCHANGE = "scoring.ai-scoring";
    public static final String AI_SCORING_QUEUE = "scoring.ai-scoring-jobs";
    public static final String AI_SCORING_DLQ = "scoring.ai-scoring-jobs.dlq";
    public static final String AI_SCORING_ROUTING_KEY = "ai-scoring-job";

    public static final String ANSWER_NOT_FOUND = "ANSWER_NOT_FOUND";
    public static final String AUTHENTICATED_PRINCIPAL_REQUIRED = "No authenticated principal";
    public static final String INVALID_ANSWER_STATUS = "INVALID_ANSWER_STATUS";
    public static final String UNSUPPORTED_TASK_TYPE = "UNSUPPORTED_TASK_TYPE";
    public static final String SCORING_PROFILE_INVALID = "SCORING_PROFILE_INVALID";
    public static final String SCORING_PROFILE_INVALID_MESSAGE =
            "This exam uses a scoring configuration that is no longer supported. "
                    + "Please ask an administrator to publish a compatible template.";
    public static final String RUNTIME_PROFILE_TASK_TYPE_MISMATCH =
            "Runtime profile does not match the allowlisted task contract";
    public static final String EXECUTABLE_SCORING_STRATEGY_MISSING =
            "No executable strategy is registered for the pinned scoring profile";
    public static final String TEMPLATE_SCORING_METHOD_MISMATCH =
            "Template scoring method disagrees with the pinned profile";
    public static final String TEMPLATE_SCORING_METHOD_UNKNOWN = "Template contains an unknown scoring method";
    public static final String AI_PROVIDER_INVALID =
            "scoring.ai.provider must be stub, openai-compatible or azure-gemini";
    public static final String UNSUPPORTED_AI_TASK_TYPE = "Unsupported AI task type: %s";
    public static final String RAW_SCORE_RANGE_INVALID = "rawScore must be between 0 and 100";
    public static final String REVIEW_VERSION_HASH_UNAVAILABLE = "SHA-256 is required by the runtime";
    public static final String UNSUPPORTED_SCORING_PROFILE = "Unsupported scoring profile: %s";
    public static final String SUBSCORE_NAME_BLANK = "subScore names must not be blank";
    public static final String SUBSCORES_RANGE_INVALID = "subScores must be between 0 and 100";
    public static final String AI_MODEL_NOT_CONFIGURED = "AI model is not configured";
    public static final String AI_REQUEST_NO_MESSAGES = "AI request has no messages";
    public static final String AI_REQUEST_SERIALIZATION_FAILED = "Could not serialize AI request";
    public static final String AI_EMPTY_RESPONSE = "AI provider returned an empty response";
    public static final String AI_RESPONSE_CONTENT_NOT_TEXT = "choices[0].message.content is not text";
    public static final String RAW_SCORE_NOT_INTEGER = "rawScore must be an integer";
    public static final String AI_RESPONSE_PARSE_FAILED = "Could not parse AI provider response";
    public static final String SUBSCORES_NOT_OBJECT = "subScores must be an object";
    public static final String SUBSCORES_MUST_CONTAIN_INTEGERS = "subScores must contain integers";
    public static final String MALFORMED_JSON_MARKDOWN_FENCE = "Malformed JSON markdown fence";
    public static final String ESSAY_RESPONSE_EMPTY = "Essay response is empty";
    public static final String ESSAY_PROMPT_EMPTY = "Essay prompt is empty";
    public static final String OPENAI_SETTING_REQUIRED = "%s is required when scoring.ai.provider=openai-compatible";
    public static final String SPEECH_MEDIA_ID_INVALID = "Speech answer does not contain a valid media ID";
    public static final String SPEECH_TENANT_ID_MISSING = "Speech answer is missing tenant ID";
    public static final String SPEECH_REFERENCE_TEXT_EMPTY = "Speech reference text is empty";
    public static final String SPEECH_MEDIA_RESOLUTION_FAILED = "Speech media resolution failed";
    public static final String SPEECH_MEDIA_UNRESOLVED = "Speech media could not be resolved";
    public static final String SPEECH_MEDIA_DOWNLOAD_FAILED = "Speech media download failed";
    public static final String SPEECH_MEDIA_EMPTY = "Speech media download was empty";
    public static final String PROMPT_IMAGE_TENANT_ID_MISSING = "Prompt image request is missing tenant ID";
    public static final String PROMPT_IMAGE_RESOLUTION_FAILED = "Prompt image resolution failed";
    public static final String PROMPT_IMAGE_UNRESOLVED = "Prompt image could not be resolved";
    public static final String PROMPT_IMAGE_DOWNLOAD_FAILED = "Prompt image download failed";
    public static final String PROMPT_IMAGE_EMPTY = "Prompt image download was empty";
    public static final String PROMPT_IMAGE_TOO_LARGE = "Prompt image is larger than the allowed size";
    public static final String PROMPT_IMAGE_TYPE_UNSUPPORTED = "Prompt image is not a PNG, JPEG or WebP file";
    public static final String AI_SOURCE_TEXT_EMPTY = "The item has no source text to score against";
    public static final String DESCRIBE_IMAGE_SOURCE_MISSING =
            "Describe Image has neither a usable image nor a reference description";
    public static final String GEMINI_FIELD_INVALID = "Gemini response field %s is missing or out of range";
    public static final String AI_MEDIAN_RUNS_INCOMPLETE =
            "Median of three needs three complete trait sets with the same traits";
    /**
     * Task types whose item score comes from the rubric (RubricScorer over Pearson trait scores): the three writing
     * tasks (phase 3) and the seven scored speaking tasks (phase 5). A provider without a rubric scorer for one of
     * them fails the answer instead of letting a generic client produce a 0-100 score: decision B of the rubric plan
     * (phase 4), so {@code openai-compatible} and {@code stub} are explicitly unsupported for these task types.
     */
    public static final Set<String> RUBRIC_SCORED_TASK_TYPES = Set.of(TASK_TYPE_SUMMARIZE_WRITTEN_TEXT,
            TASK_TYPE_WRITE_ESSAY, TASK_TYPE_SUMMARIZE_SPOKEN_TEXT, TASK_TYPE_READ_ALOUD, TASK_TYPE_REPEAT_SENTENCE,
            TASK_TYPE_DESCRIBE_IMAGE, TASK_TYPE_RE_TELL_LECTURE, TASK_TYPE_RESPOND_TO_A_SITUATION,
            TASK_TYPE_SUMMARIZE_GROUP_DISCUSSION, TASK_TYPE_ANSWER_SHORT_QUESTION);
    public static final String AI_RUBRIC_SCORER_UNAVAILABLE = "AI_RUBRIC_SCORER_UNAVAILABLE";
    public static final String AI_RUBRIC_UNRESOLVED = "AI_RUBRIC_UNRESOLVED";
    public static final String AI_RUBRIC_MISSING = "AI_RUBRIC_MISSING";
    /** The rubric version names an Azure band-mapping table this code does not declare; the answer is not scored. */
    public static final String AI_AZURE_BAND_MAPPING_UNKNOWN = "AI_AZURE_BAND_MAPPING_UNKNOWN";
    /**
     * Hesitation words a speech transcript may carry; Score Guide p.16 ignores hesitations and filled pauses when
     * Read Aloud and Repeat Sentence Content are counted, so they are removed before the words are aligned.
     */
    public static final Set<String> SPEECH_FILLER_WORDS = Set.of("uh", "um", "er", "erm", "ah", "eh", "hmm", "mm",
            "uhm", "umm");
    /** Marks criteria scores stored on the Pearson trait scales of a rubric version (not the legacy 0-100 map). */
    public static final String CRITERIA_SCALE_PEARSON_V1 = "PEARSON_V1";
    /** Detail key of the stored word count: Read Aloud's passage length N, a writing answer's length for Form. */
    public static final String DETAIL_WORD_COUNT = "wordCount";
    public static final String AI_SCORER_DUPLICATE = "More than one AI scorer handles task type %s";
    public static final String ANSWER_KEY_EMPTY = "Short-question answer key has no accepted answer";
    public static final String AI_DETAIL_SERIALIZATION_FAILED = "Could not serialize the AI score detail";
    // Vendor failures carry the classification code only, never the provider body.
    public static final String AI_VENDOR_REQUEST_FAILED = "%s request failed: %s";
    public static final String AUDIO_UNSUPPORTED = "Speech audio is not a readable PCM WAV recording";
    public static final String AUDIO_TOO_LONG = "Speech audio is longer than %d seconds";
    public static final String AI_PRACTICE_SPEECH_VENDOR_INVALID =
            "scoring.ai.practice-speech-vendor must be gateway or azure";
    /** Stored as the Describe Image fallback reason when the item has no picture reference at all. */
    public static final String DESCRIBE_IMAGE_NO_REFERENCE = "NO_IMAGE_REFERENCE";
    /** Shown to a practice student whose recording had no speech; no model is asked for feedback then. */
    public static final String PRACTICE_NO_SPEECH_FEEDBACK_VI = "Hệ thống không nghe thấy giọng nói trong bản ghi. "
            + "Hãy kiểm tra micro và nói rõ ràng ngay khi bắt đầu ghi âm.";
    public static final String PRACTICE_NO_SPEECH_FEEDBACK_EN = "No speech was heard in the recording. Check your "
            + "microphone and speak clearly as soon as recording starts.";
    public static final String PRACTICE_FEEDBACK_INVALID = "The feedback model returned no usable feedback";

    private ScoringConstants() {
    }
}
