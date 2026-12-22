package com.pte.itembank.internal.generation.constant;

/** Centralized codes, messages and limits for AI question generation. */
public final class QuestionGenerationConstants {

    public static final String GENERATION_DISABLED = "GENERATION_DISABLED";
    public static final String AI_GENERATION_DISABLED = "AI_GENERATION_DISABLED";
    public static final String GENERATION_TASK_TYPE_UNSUPPORTED = "GENERATION_TASK_TYPE_UNSUPPORTED";
    public static final String GENERATION_COUNT_OUT_OF_RANGE = "GENERATION_COUNT_OUT_OF_RANGE";
    public static final String GENERATION_CEFR_INVALID = "GENERATION_CEFR_INVALID";
    public static final String GENERATION_POOL_INVALID = "GENERATION_POOL_INVALID";
    public static final String GENERATION_TOPIC_HINT_INVALID = "GENERATION_TOPIC_HINT_INVALID";
    public static final String GENERATION_DAILY_LIMIT_REACHED = "GENERATION_DAILY_LIMIT_REACHED";
    public static final String GENERATION_GLOBAL_LIMIT_REACHED = "GENERATION_GLOBAL_LIMIT_REACHED";
    /** No longer returned: a busy system queues the job instead (cap enforced at claim). Kept for old clients' code maps. */
    @Deprecated
    public static final String GENERATION_TOO_MANY_JOBS = "GENERATION_TOO_MANY_JOBS";
    public static final String GENERATION_JOB_ALREADY_RUNNING = "GENERATION_JOB_ALREADY_RUNNING";
    public static final String GENERATION_JOB_NOT_FOUND = "GENERATION_JOB_NOT_FOUND";
    public static final String GENERATION_JOB_NOT_CANCELLABLE = "GENERATION_JOB_NOT_CANCELLABLE";

    public static final String GENERATION_DISABLED_MESSAGE = "AI question generation is turned off.";
    public static final String GENERATION_TASK_TYPE_UNSUPPORTED_MESSAGE =
            "AI generation does not support this task type yet.";
    public static final String GENERATION_COUNT_OUT_OF_RANGE_MESSAGE =
            "Choose between 1 and the maximum number of questions per job.";
    public static final String GENERATION_CEFR_INVALID_MESSAGE = "Choose a valid CEFR level.";
    public static final String GENERATION_POOL_INVALID_MESSAGE = "Choose the practice or the exam pool.";
    public static final String GENERATION_TOPIC_HINT_INVALID_MESSAGE =
            "The topic may only contain letters, numbers, spaces and basic punctuation (up to 200 characters).";
    public static final String GENERATION_DAILY_LIMIT_REACHED_MESSAGE = "You reached the daily generation limit.";
    public static final String GENERATION_GLOBAL_LIMIT_REACHED_MESSAGE =
            "The platform reached the daily generation limit.";
    public static final String GENERATION_JOB_ALREADY_RUNNING_MESSAGE =
            "You already have a generation job in progress.";
    public static final String GENERATION_JOB_NOT_FOUND_MESSAGE = "Generation job not found.";
    public static final String GENERATION_JOB_NOT_CANCELLABLE_MESSAGE = "This generation job already finished.";
    public static final String GENERATION_STEP_UNKNOWN = "GENERATION_STEP_UNKNOWN";
    public static final String GENERATION_STEP_UNKNOWN_MESSAGE = "The step must be WRITTEN, REVIEWED or MEDIA.";

    /** Provider failure codes (also stored as item failure codes). */
    public static final String GENERATION_PROVIDER_AUTH = "GENERATION_PROVIDER_AUTH";
    public static final String GENERATION_PROVIDER_UNAVAILABLE = "GENERATION_PROVIDER_UNAVAILABLE";
    public static final String GENERATION_PROVIDER_REJECTED = "GENERATION_PROVIDER_REJECTED";
    public static final String GENERATION_EMPTY_RESPONSE = "GENERATION_EMPTY_RESPONSE";

    /** Item failure codes. */
    public static final String GENERATION_ITEMBANK_REJECTED = "GENERATION_ITEMBANK_REJECTED";
    public static final String GENERATION_DUPLICATE_CONTENT = "GENERATION_DUPLICATE_CONTENT";
    /**
     * Every round was refused by the review, so the question is not saved: rules that cannot all be met (for example
     * two notes of the reviewer prompt that contradict each other) are the usual cause. The note is the last fix.
     */
    public static final String GENERATION_REVIEW_REFUSED = "GENERATION_REVIEW_REFUSED";
    public static final String GENERATION_CALL_BUDGET_EXCEEDED = "GENERATION_CALL_BUDGET_EXCEEDED";
    public static final String GENERATION_SCHEMA_INVALID = "GENERATION_SCHEMA_INVALID";
    // Why a model draft broke its schema; the job stores it as the item failure note.
    public static final String DRAFT_ARRAY_ITEM_EMPTY = "Empty item in array: %s";
    public static final String DRAFT_ARRAY_ITEM_NOT_INTEGER = "Non-integer item in array: %s";
    public static final String DRAFT_ARRAY_MISSING = "Missing or empty required array: %s";
    public static final String DRAFT_FIELD_MISSING = "Missing or empty required field: %s";
    public static final String DRAFT_JSON_UNREADABLE = "Failed to parse JSON response";
    public static final String DRAFT_SERIES_MISSING = "Missing or empty required field: series";
    public static final String DRAFT_SERIES_VALUES_MISSING = "Series needs a values array";
    public static final String DRAFT_SERIES_VALUES_NOT_NUMBERS = "Series values must be numbers";
    public static final String DRAFT_SLOTS_INVALID = "Missing or invalid slots array";
    public static final String DRAFT_TASK_TYPE_UNSUPPORTED = "Unsupported task type: %s";
    public static final String DRAFT_TURNS_MISSING = "Missing or empty required field: turns";
    public static final String PICTURE_PROMPT_TOO_SHORT =
            "The image prompt must describe the picture in at least %d characters";
    public static final String PICTURE_KEY_POINTS_OUT_OF_RANGE = "Must have %d-%d key points, got %d";
    public static final String GENERATION_VALIDATION_FAILED = "GENERATION_VALIDATION_FAILED";
    public static final String GENERATION_REVIEW_FAILED = "GENERATION_REVIEW_FAILED";
    public static final String GENERATION_REVIEW_PARSING_FAILED = "GENERATION_REVIEW_PARSING_FAILED";
    public static final String GENERATION_NO_GENERATOR = "GENERATION_NO_GENERATOR";
    public static final String GENERATION_INTERNAL_ERROR = "GENERATION_INTERNAL_ERROR";
    public static final String GENERATION_REQUESTER_NOT_ALLOWED = "GENERATION_REQUESTER_NOT_ALLOWED";
    public static final String GENERATION_AUDIO_DURATION_OUT_OF_RANGE = "GENERATION_AUDIO_DURATION_OUT_OF_RANGE";
    public static final String GENERATION_MEDIA_FAILED = "GENERATION_MEDIA_FAILED";
    public static final String GENERATION_AI_PROVIDER_UNAVAILABLE = "GENERATION_AI_PROVIDER_UNAVAILABLE";
    public static final String GENERATION_AI_PROVIDER_FAILED = "GENERATION_AI_PROVIDER_FAILED";

    /** Startup validation messages: never include configured values. */
    public static final String CONFIG_STUB_PROFILE_ONLY =
            "itembank.generation.stub may only be enabled with the test, local or local-schema profile.";
    public static final String CONFIG_ALL_VOICES_DISABLED =
            "itembank.generation.kokoro.voices-disabled switches every speech voice off; leave at least one enabled.";
    public static final String CONFIG_LLM_BASE_URL_REQUIRED = "itembank.generation.llm.base-url is required.";
    public static final String CONFIG_LLM_BASE_URL_INVALID =
            "itembank.generation.llm.base-url must be an https URL (http only for local profiles).";
    public static final String CONFIG_LLM_API_KEY_REQUIRED = "itembank.generation.llm.api-key is required.";
    public static final String CONFIG_LLM_MODEL_REQUIRED =
            "itembank.generation.llm generator and reviewer models are required.";

    /** Questions one standalone job may ask for; batch children are sized by the batch's parallel runs instead. */
    public static final int MAX_ITEMS_PER_JOB_HARD_LIMIT = 10;
    /** A batch size or daily limit of exactly 0 means unlimited. */
    public static final int UNLIMITED = 0;
    public static final int MAX_TOPIC_HINT_LENGTH = 500;
    public static final int MAX_FAILURE_NOTE_LENGTH = 300;
    public static final int MAX_PAGE_SIZE = 50;
    public static final long SUBMIT_ADVISORY_LOCK_KEY = 7_340_034L;
    /** Serializes worker claims across instances; must differ from {@link #SUBMIT_ADVISORY_LOCK_KEY}. */
    public static final long CLAIM_ADVISORY_LOCK_KEY = 7_340_035L;
    public static final int META_SCHEMA_VERSION = 1;
    public static final String PROMPT_VERSION = "2026-11-07";
    public static final int ESTIMATED_SECONDS_TEXT = 45;
    public static final int ESTIMATED_SECONDS_MEDIA = 90;
    public static final String WORKER_ID_PREFIX = "gen-";
    public static final String EXECUTOR_NAME = "questionGenerationExecutor";
    public static final String EXECUTOR_THREAD_PREFIX = "question-gen-";
    public static final String STUB_GENERATOR_NAME = "stub";
    public static final String STUB_TASK_TYPE = "MC_READING_SINGLE";

    public static final String PROMPT_CATEGORY_GENERATION = "GENERATION";
    public static final String PROMPT_CATEGORY_REVIEW = "REVIEW";
    public static final String PROMPT_CATEGORY_SCORING = "SCORING";
    public static final String PROMPT_CATEGORY_SHARED = "SHARED";
    public static final String PROMPT_KEY_COMMON_GENERATOR = "COMMON_GENERATOR";
    public static final String PROMPT_KEY_REVIEWER = "REVIEWER";
    /** The reviewer that looks at a drawn chart (a second REVIEWER prompt). */
    public static final String PROMPT_KEY_IMAGE_REVIEWER = "CHART_IMAGE_REVIEWER";
    public static final String PROMPT_KEY_PICTURE_REVIEWER = "PICTURE_IMAGE_REVIEWER";
    /** The writer prompt of a Describe Image question whose image is painted, not drawn from data. */
    public static final String PROMPT_KEY_DESCRIBE_IMAGE_PICTURE = "DESCRIBE_IMAGE_PICTURE";
    public static final String TASK_DESCRIBE_IMAGE = "DESCRIBE_IMAGE";
    public static final String GENERATION_IMAGE_FAILED = "GENERATION_IMAGE_FAILED";
    public static final String GENERATION_IMAGE_KIND_INVALID = "GENERATION_IMAGE_KIND_INVALID";
    public static final String GENERATION_IMAGE_KIND_INVALID_MESSAGE = "Image kind must be AUTO, CHART or PICTURE.";
    public static final String IMAGE_FALLBACK_NOTE = "The AI picture could not be made; switched to a chart. ";
    public static final String GENERATION_IMAGE_REVIEW_FAILED = "GENERATION_IMAGE_REVIEW_FAILED";
    /** What the writer is told when a draft is sent back for something other than the content reviewer's notes. */
    public static final String FEEDBACK_INVALID =
            "Your previous answer could not be used. Fix this and return the complete JSON again:";
    public static final String FEEDBACK_DUPLICATE =
            "This exact content already exists in the bank. Write a different item on another angle of the topic.";
    public static final String FEEDBACK_AUDIO_LENGTH =
            "The spoken text gave audio outside the allowed length for this task type. Adjust its length:";
    public static final String FEEDBACK_IMAGE =
            "The chart drawn from your data was rejected by the image reviewer. Keep category labels short (at most "
                    + "two or three words) and fix these issues:";
    public static final String PROMPT_SECTION_INTRO_ID = "intro";
    public static final String PROMPT_SECTION_INTRO_TITLE = "Overview";
    public static final String PROMPT_SECTION_PLACEHOLDERS_ID = "placeholders";
    public static final String PROMPT_SECTION_PLACEHOLDERS_TITLE = "Placeholders";
    public static final String ENGINE_LLM = "LLM";
    public static final String ENGINE_TTS = "TTS";
    public static final String ENGINE_CHART = "CHART";
    public static final String PROMPT_SEED_PATTERN = "classpath*:question-generation/prompt-seeds/*.json";
    public static final String PROMPT_CODE_LANGUAGE = "json";
    public static final String PROMPT_CONTENT_UNREADABLE = "A stored prompt could not be read as JSON.";
    public static final String PROMPT_NOT_FOUND = "AI_PROMPT_NOT_FOUND";
    public static final String PROMPT_NOT_FOUND_MESSAGE = "Prompt not found.";

    /** How much of a saved question a batch's result card previews: the start of its prompt and of each option. */
    public static final int BATCH_PREVIEW_PROMPT_CHARS = 280;
    public static final int BATCH_PREVIEW_OPTION_CHARS = 80;
    public static final int BATCH_PREVIEW_MAX_OPTIONS = 4;

    private QuestionGenerationConstants() {
    }
}
