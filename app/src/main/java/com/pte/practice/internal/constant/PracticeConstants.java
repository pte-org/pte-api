package com.pte.practice.internal.constant;

import java.util.Set;

/** Stable practice catalog, session and validation constants. */
public final class PracticeConstants {

    /** How long a free-practice session stays open before the expiry sweeper closes it. */
    public static final java.time.Duration FREE_PRACTICE_SESSION_LIFETIME = java.time.Duration.ofHours(24);
    /** Slack added to a mock test's own length before its session expires. */
    public static final java.time.Duration MOCK_TEST_DEADLINE_BUFFER = java.time.Duration.ofMinutes(30);

    public static final String PRACTICE_ENTITLEMENT_PATH = "/api/v1/student/practice/entitlement";
    public static final String PRACTICE_CATALOG_PATH = "/api/v1/student/practice/catalog";
    public static final String PRACTICE_PROGRESS_PATH = "/api/v1/student/practice/progress";
    public static final String PRACTICE_SESSION_PATH = "/api/v1/student/practice/sessions";
    public static final String PRACTICE_PROFILE_PATH = "/api/v1/student/practice/profile";
    public static final String PRACTICE_PROFILE_AVATAR_SEGMENT = "/avatar";
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String PRACTICE_WEB_ENABLED_PROPERTY = "practice.web.enabled";
    public static final String PRACTICE_STRICT_ENTITLEMENT_ENABLED_PROPERTY =
            "practice.strict-entitlement.enabled";

    public static final String PRACTICE_NOT_ENTITLED = "PRACTICE_NOT_ENTITLED";
    public static final String PRACTICE_IDEMPOTENCY_KEY_REQUIRED = "PRACTICE_IDEMPOTENCY_KEY_REQUIRED";
    public static final String PRACTICE_IDEMPOTENCY_KEY_INVALID = "PRACTICE_IDEMPOTENCY_KEY_INVALID";
    public static final String PRACTICE_IDEMPOTENCY_KEY_REUSED = "PRACTICE_IDEMPOTENCY_KEY_REUSED";
    public static final String PRACTICE_STALE_SESSION_VERSION = "PRACTICE_STALE_SESSION_VERSION";
    public static final String PRACTICE_SESSION_NOT_FOUND = "PRACTICE_SESSION_NOT_FOUND";
    public static final String PRACTICE_SESSION_NOT_STARTABLE = "PRACTICE_SESSION_NOT_STARTABLE";
    public static final String PRACTICE_SESSION_EXPIRED = "PRACTICE_SESSION_EXPIRED";
    public static final String PRACTICE_UNSUPPORTED_RUNTIME = "PRACTICE_UNSUPPORTED_RUNTIME";
    public static final String PRACTICE_CAPABILITY_MISMATCH = "PRACTICE_CAPABILITY_MISMATCH";
    public static final String PRACTICE_CONTENT_NOT_READY = "PRACTICE_CONTENT_NOT_READY";
    public static final String PRACTICE_TIMED_MODE_UNAVAILABLE = "PRACTICE_TIMED_MODE_UNAVAILABLE";
    public static final String PRACTICE_CONFIDENCE_REQUIRED = "PRACTICE_CONFIDENCE_REQUIRED";
    public static final String PRACTICE_ANSWER_INVALID = "PRACTICE_ANSWER_INVALID";
    public static final String PRACTICE_ANSWER_PAYLOAD_REQUIRED = "PRACTICE_ANSWER_PAYLOAD_REQUIRED";
    public static final String PRACTICE_DETERMINISTIC_SCORING_UNAVAILABLE =
            "PRACTICE_DETERMINISTIC_SCORING_UNAVAILABLE";
    public static final String PRACTICE_PRODUCT_NOT_FOUND = "PRACTICE_PRODUCT_NOT_FOUND";
    public static final String PRACTICE_QUESTION_COUNT_INVALID = "Question count must be at least 1";
    public static final String PRACTICE_EXAM_DATE_INVALID = "PRACTICE_EXAM_DATE_INVALID";
    public static final String PRACTICE_SCORING_RATE_LIMITED = "PRACTICE_SCORING_RATE_LIMITED";
    public static final String PRACTICE_SCORING_RETRY_NOT_ALLOWED = "PRACTICE_SCORING_RETRY_NOT_ALLOWED";
    public static final String PRACTICE_SCORING_ALREADY_REQUESTED = "PRACTICE_SCORING_ALREADY_REQUESTED";
    public static final String PRACTICE_SCORING_NOT_AVAILABLE = "PRACTICE_SCORING_NOT_AVAILABLE";
    public static final String PRACTICE_MOCK_TEST_NOT_FINISHED = "PRACTICE_MOCK_TEST_NOT_FINISHED";
    /** How long one queued AI job is expected to hold a worker; spaces out the recovery clocks of a batch. */
    public static final long PRACTICE_SCORING_QUEUE_SLOT_SECONDS = 30L;
    public static final String PRACTICE_SCORING_EXCHANGE = "pte.practice.scoring";
    public static final String PRACTICE_SCORING_DLX = "pte.practice.scoring.dlx";
    public static final String PRACTICE_SCORING_QUEUE = "pte.practice.scoring.jobs";
    public static final String PRACTICE_SCORING_DLQ = "pte.practice.scoring.jobs.dlq";
    public static final String PRACTICE_SCORING_ROUTING_KEY = "practice.scoring.score";
    public static final String PRACTICE_MEDIA_BINDING_REQUIRED = "PRACTICE_MEDIA_BINDING_REQUIRED";
    public static final String PRACTICE_MEDIA_SESSION_NOT_LIVE = "PRACTICE_MEDIA_SESSION_NOT_LIVE";
    public static final String PRACTICE_MEDIA_ITEM_NOT_RECORDABLE = "PRACTICE_MEDIA_ITEM_NOT_RECORDABLE";

    public static final String PRACTICE_IDEMPOTENCY_KEY_REQUIRED_MESSAGE =
            "Retry this practice action with a stable Idempotency-Key.";
    public static final String PRACTICE_IDEMPOTENCY_KEY_INVALID_MESSAGE =
            "Idempotency-Key must be between 1 and 128 characters.";
    public static final String PRACTICE_IDEMPOTENCY_KEY_REUSED_MESSAGE =
            "This request key was already used for a different practice request.";
    public static final String PRACTICE_STALE_SESSION_VERSION_MESSAGE =
            "This practice session changed in another tab. Reload before continuing.";
    public static final String PRACTICE_SESSION_NOT_STARTABLE_MESSAGE =
            "This practice session is not ready for that action.";
    public static final String PRACTICE_SESSION_EXPIRED_MESSAGE =
            "This practice session has expired.";
    public static final String PRACTICE_UNSUPPORTED_RUNTIME_MESSAGE =
            "This practice task is not available in the current runtime.";
    public static final String PRACTICE_CAPABILITY_MISMATCH_MESSAGE =
            "This device does not support all capabilities required by the selected practice.";
    public static final String PRACTICE_CONTENT_NOT_READY_MESSAGE =
            "This practice content is not ready yet.";
    public static final String PRACTICE_TIMED_MODE_UNAVAILABLE_MESSAGE =
            "Timed practice is not available for this task right now. Practice without a timer instead.";
    public static final String PRACTICE_CONFIDENCE_REQUIRED_MESSAGE =
            "Choose a confidence level before submitting an answered practice item.";
    public static final String PRACTICE_ANSWER_INVALID_MESSAGE =
            "This answer does not match the selected practice task.";
    public static final String PRACTICE_ANSWER_PAYLOAD_REQUIRED_MESSAGE =
            "Provide an answer before submitting this practice item.";
    public static final String PRACTICE_DETERMINISTIC_SCORING_UNAVAILABLE_MESSAGE =
            "Practice scoring is temporarily unavailable. Please submit this answer again.";
    public static final String PRACTICE_SCORING_RATE_LIMITED_MESSAGE =
            "You are submitting answers too quickly. Wait a moment and try again.";
    public static final String PRACTICE_SCORING_RETRY_NOT_ALLOWED_MESSAGE =
            "This answer cannot be scored again.";
    public static final String PRACTICE_SCORING_ALREADY_REQUESTED_MESSAGE =
            "This answer has already been scored. Re-do the question to score it again.";
    public static final String PRACTICE_SCORING_NOT_AVAILABLE_MESSAGE =
            "Only a submitted speaking or writing answer can be scored.";
    public static final String PRACTICE_MOCK_TEST_NOT_FINISHED_MESSAGE =
            "Submit the whole mock test before scoring it.";
    public static final String PRACTICE_PRODUCT_NOT_FOUND_MESSAGE =
            "The requested practice product is not available.";
    public static final String PRACTICE_MEDIA_BINDING_REQUIRED_MESSAGE =
            "This recording must belong to the active practice task.";
    public static final String PRACTICE_MEDIA_SESSION_NOT_LIVE_MESSAGE =
            "The practice session is no longer accepting recordings.";
    public static final String PRACTICE_MEDIA_ITEM_NOT_RECORDABLE_MESSAGE =
            "This practice task does not accept a recording.";
    public static final String PRACTICE_EXAM_DATE_INVALID_MESSAGE =
            "Exam date must be today or within the next 2 years";

    public static final String PRACTICE_PRODUCT_CODE = "PTE_CORE_PRACTICE";
    public static final String PRACTICE_PRODUCT_TITLE = "PTE Core Practice";
    public static final String PRACTICE_DEFAULT_DISPLAY_NAME = "Practice";
    public static final String PRACTICE_PERSISTED_CATALOG_PROVENANCE = "PERSISTED_CANONICAL_CATALOG";
    public static final String PRACTICE_RUNTIME_REGISTRY_PROVENANCE = "CANONICAL_RUNTIME_REGISTRY";
    public static final String PRACTICE_RUNTIME_CONTRACT_READY_STATUS = "RUNTIME_CONTRACT_READY";
    public static final String PRACTICE_SERVER_READY_STATUS = "SERVER_READY";
    public static final String PRACTICE_SERVER_NOT_READY_STATUS = "SERVER_NOT_READY";
    public static final String PRACTICE_RUNTIME_ONLY_STATUS = "RUNTIME_ONLY_NO_PERSISTED_CONTENT";
    public static final String PRACTICE_NEXT_ACTION = "NEXT";
    public static final String PRACTICE_UNKNOWN_TASK_CODE = "UNKNOWN";
    public static final String PRACTICE_SHA256_UNAVAILABLE = "SHA-256 is unavailable";
    public static final String PRACTICE_CATALOG_VERSION = "2026.10";
    /** Task codes the exam knows but practice never offers (the exam-only unscored warm-up). */
    public static final Set<String> PRACTICE_HIDDEN_TASK_CODES = Set.of("PERSONAL_INTRODUCTION");
    /** Drag-and-drop and dropdown blank tasks: their options are stored in answer order. */
    public static final Set<String> BLANK_TASK_CODES = Set.of("FILL_IN_THE_BLANKS_DRAG_AND_DROP", "FILL_IN_THE_BLANKS_DROPDOWN");
    /** Every exam renderer except the hidden Personal Introduction. */
    public static final Set<String> PRACTICE_CLIENT_SUPPORTED_RENDERER_KEYS = Set.of(
            "READ_ALOUD_V1",
            "REPEAT_SENTENCE_V1",
            "DESCRIBE_IMAGE_V1",
            "RE_TELL_LECTURE_V1",
            "ANSWER_SHORT_QUESTION_V1",
            "RESPOND_TO_A_SITUATION_V1",
            "SUMMARIZE_GROUP_DISCUSSION_V1",
            "SUMMARIZE_WRITTEN_TEXT_V1",
            "WRITE_ESSAY_V1",
            "MC_READING_SINGLE_V1",
            "MC_READING_MULTIPLE_V1",
            "RE_ORDER_PARAGRAPHS_V1",
            "FILL_IN_THE_BLANKS_DRAG_AND_DROP_V1",
            "FILL_IN_THE_BLANKS_DROPDOWN_V1",
            "SUMMARIZE_SPOKEN_TEXT_V1",
            "MC_LISTENING_SINGLE_V1",
            "MC_LISTENING_MULTIPLE_V1",
            "FILL_IN_THE_BLANKS_TYPE_IN_V1",
            "HIGHLIGHT_CORRECT_SUMMARY_V1",
            "SELECT_MISSING_WORD_V1",
            "HIGHLIGHT_INCORRECT_WORDS_V1",
            "WRITE_FROM_DICTATION_V1");
    public static final Set<String> PRACTICE_RECORDING_RENDERER_KEYS = Set.of(
            "READ_ALOUD_V1",
            "REPEAT_SENTENCE_V1",
            "DESCRIBE_IMAGE_V1",
            "RE_TELL_LECTURE_V1",
            "ANSWER_SHORT_QUESTION_V1",
            "RESPOND_TO_A_SITUATION_V1",
            "SUMMARIZE_GROUP_DISCUSSION_V1");
    /** Sessions have no session-wide limit since V3; the field stays on the wire as 0 for older clients. */
    public static final int PRACTICE_NO_SESSION_TIME_LIMIT_SECONDS = 0;
    /** No count in the start request: every published question of the task type (students submit question by question). */
    public static final int PRACTICE_ALL_QUESTIONS = Integer.MAX_VALUE;
    public static final String PRACTICE_MOCK_TEST_PATH = "/api/v1/student/practice/mock-tests";
    public static final String PRACTICE_ADMIN_PATH = "/api/v1/admin/practice";
    public static final String PRACTICE_MOCK_TEST_NOT_FOUND = "PRACTICE_MOCK_TEST_NOT_FOUND";
    public static final String PRACTICE_MOCK_TEST_NOT_FOUND_MESSAGE = "This mock test is not available";
    public static final String PRACTICE_MOCK_TEST_TEMPLATE_MISSING = "PRACTICE_MOCK_TEST_TEMPLATE_MISSING";
    public static final String PRACTICE_MOCK_TEST_TEMPLATE_MISSING_MESSAGE =
            "There is no active Score Template to build mock tests from";
    public static final String PRACTICE_MOCK_TEST_BANK_INSUFFICIENT = "PRACTICE_MOCK_TEST_BANK_INSUFFICIENT";
    public static final String PRACTICE_MOCK_TEST_TITLE_PREFIX = "PTE Academic Full Mock Test ";
    /** Most tests built automatically from the bank; more questions beyond this only reduce repeats. */
    public static final int PRACTICE_MOCK_TEST_AUTO_LIMIT = 20;
    public static final long PRACTICE_MOCK_TEST_ADVISORY_LOCK = 261025_01L;
    public static final String PRACTICE_SESSION_REQUEST_INVALID = "PRACTICE_SESSION_REQUEST_INVALID";
    public static final String PRACTICE_SESSION_REQUEST_INVALID_MESSAGE =
            "Choose either task types, a skill or a mock test, not a mix";
    /** Sessions started before V3 carry no question count and keep the old one-item-per-task behaviour. */
    public static final int PRACTICE_LEGACY_QUESTION_COUNT = 1;
    /**
     * Prompt audio/image link lifetime. Equal to the media module's signing cap (longer requests are clamped to
     * it anyway); the client reloads the session when a link has expired.
     */
    public static final long PRACTICE_PROMPT_MEDIA_TTL_SECONDS = 900L;
    /** Playback link for the student's own recording; equal to the media module's signing cap. */
    public static final long PRACTICE_RECORDING_PLAYBACK_TTL_SECONDS = 900L;
    public static final int PRACTICE_PROGRESS_MAX_SESSIONS = 100;
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;
    public static final int MAX_ANSWER_PAYLOAD_LENGTH = 16_384;

    public static final int ENTITLEMENT_REFRESH_SECONDS = 300;

    /** Why a written answer got its Form score; shown to the student beside the other criteria. */
    public static final String FORM_REASON_MET = "Form is met: %d words.";
    public static final String FORM_REASON_MET_ONE_SENTENCE = "Form is met: %d words in one sentence.";
    public static final String FORM_REASON_ALL_CAPS =
            "Form is 0 because the response is written entirely in capital letters. A Form of 0 makes the whole score 0.";
    public static final String FORM_REASON_NO_PUNCTUATION =
            "Form is 0 because the response has no punctuation. A Form of 0 makes the whole score 0.";
    public static final String FORM_REASON_BULLETS = "Form is 0 because the response is only bullet points or very "
            + "short sentences. A Form of 0 makes the whole score 0.";
    public static final String FORM_REASON_NOT_ONE_SENTENCE = "Form is 0 because the response must be one single "
            + "sentence, but it has %d sentences. A Form of 0 makes the whole score 0.";
    public static final String FORM_REASON_LENGTH =
            "Form is 0 because the response has %d words, outside the allowed length. A Form of 0 makes the whole score 0.";

    private PracticeConstants() {
    }
    public static final String OPERATION_KEY_FORMAT = "%s:%s:%s";
    public static final String OPERATION_RECEIPT = "{}";
}
