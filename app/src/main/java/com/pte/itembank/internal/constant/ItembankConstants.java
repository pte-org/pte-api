package com.pte.itembank.internal.constant;

/** Centralized codes/labels for itembank. */
public final class ItembankConstants {

    public static final String QUESTION_DELETE_NOT_ALLOWED = "QUESTION_DELETE_NOT_ALLOWED";
    public static final String QUESTION_DELETE_NOT_ALLOWED_MESSAGE = "Only a draft that has never been published can be deleted. Legacy drafts with unknown history are protected.";
    public static final String QUESTION_AGGREGATE = "Question";
    public static final String QUESTION_DRAFT_DELETED = "QuestionDraftDeleted";
    public static final String QUESTION_DRAFT_DELETED_SUMMARY = "Unused question draft removed.";

    public static final String QUESTION_NOT_FOUND = "QUESTION_NOT_FOUND";
    public static final String INVALID_QUESTION_FIELDS = "INVALID_QUESTION_FIELDS";
    public static final String INVALID_QUESTION_TYPE = "INVALID_QUESTION_TYPE";
    public static final String UNKNOWN_TASK_TYPE = "UNKNOWN_TASK_TYPE";
    public static final String INVALID_CEFR_LEVEL = "CEFR level must be one of A1, A2, B1, B2, C1, C2";
    public static final String CEFR_LEVEL_REQUIRED = "CEFR_LEVEL_REQUIRED";
    public static final String BULK_TARGET_REQUIRED = "Pick the questions, or ask for all of them";
    /** The most questions one bulk step handles; the rest are left for the next one. */
    public static final int BULK_STATUS_MAX = 1000;
    public static final String TASK_TYPE_KEY_INVALID = "TASK_TYPE_KEY_INVALID";
    public static final String TASK_TYPE_KEY_ALREADY_USED = "TASK_TYPE_KEY_ALREADY_USED";
    public static final String TASK_TYPE_DISPLAY_NAME_ALREADY_USED = "TASK_TYPE_DISPLAY_NAME_ALREADY_USED";
    public static final String TASK_TYPE_DISPLAY_NAME_INVALID = "TASK_TYPE_DISPLAY_NAME_INVALID";
    public static final String TASK_TYPE_CAPABILITY_NOT_FOUND = "TASK_TYPE_CAPABILITY_NOT_FOUND";
    public static final String TASK_TYPE_RUNTIME_LOCKED = "TASK_TYPE_RUNTIME_LOCKED";
    public static final String TASK_TYPE_STANDARD_RUNTIME_IMMUTABLE = "TASK_TYPE_STANDARD_RUNTIME_IMMUTABLE";
    public static final String TASK_TYPE_CUSTOM_CREATION_DISABLED = "TASK_TYPE_CUSTOM_CREATION_DISABLED";
    public static final String UNSUPPORTED_RUNTIME_CONTRACT = "UNSUPPORTED_RUNTIME_CONTRACT";

    public static final String TASK_TYPE_KEY_INVALID_MESSAGE =
            "Use a key with letters, numbers, and underscores, beginning with a letter.";
    public static final String TASK_TYPE_KEY_ALREADY_USED_MESSAGE =
            "That task type key is already in use.";
    public static final String TASK_TYPE_DISPLAY_NAME_ALREADY_USED_MESSAGE =
            "That display name is already used. Choose a different name.";
    public static final String TASK_TYPE_DISPLAY_NAME_INVALID_MESSAGE =
            "Enter a display name between 1 and 128 characters.";
    public static final String TASK_TYPE_CAPABILITY_NOT_FOUND_MESSAGE =
            "The selected task screen is no longer available for new configuration.";
    public static final String TASK_TYPE_RUNTIME_LOCKED_MESSAGE =
            "This task type is used by a published template, so its runtime contract is locked.";
    public static final String TASK_TYPE_STANDARD_RUNTIME_IMMUTABLE_MESSAGE =
            "Standard task types have a fixed screen, contract and section; only display metadata can be changed.";
    public static final String TASK_TYPE_CUSTOM_CREATION_DISABLED_MESSAGE =
            "Custom task types are temporarily unavailable while the platform rollout is being verified.";

    public static final String TASK_TYPE_AUDIT_AGGREGATE = "TASK_TYPE";
    public static final String TASK_TYPE_CREATED = "CREATED";
    public static final String TASK_TYPE_UPDATED = "UPDATED";
    public static final String TASK_TYPE_RUNTIME_UPDATED = "RUNTIME_CONTRACT_UPDATED";
    public static final String TASK_TYPE_RETIRED = "RETIRED";
    public static final String TASK_TYPE_REACTIVATED = "REACTIVATED";
    public static final String TASK_TYPE_SUBMITTED = "SUBMITTED_FOR_APPROVAL";
    public static final String TASK_TYPE_APPROVED = "APPROVED";
    public static final String TASK_TYPE_PUBLISHED = "PUBLISHED";
    public static final String TASK_TYPE_DUPLICATE_REJECTED = "DUPLICATE_REJECTED";
    public static final String TASK_TYPE_RUNTIME_LOCK_CONFLICT = "RUNTIME_LOCK_CONFLICT";
    public static final String TASK_TYPE_LEGACY_ADAPTER_USED = "LEGACY_ADAPTER_USED";

    // Task-type-specific validation codes
    public static final String AUDIO_PROMPT_REQUIRED = "AUDIO_PROMPT_REQUIRED";
    public static final String IMAGE_PROMPT_REQUIRED = "IMAGE_PROMPT_REQUIRED";
    public static final String PROMPT_TEXT_REQUIRED = "PROMPT_TEXT_REQUIRED";
    public static final String WORD_COUNT_REQUIRED = "WORD_COUNT_REQUIRED";
    public static final String OPTIONS_REQUIRED = "OPTIONS_REQUIRED";
    public static final String CORRECT_OPTION_REQUIRED = "CORRECT_OPTION_REQUIRED";
    public static final String CORRECT_ANSWER_REQUIRED = "CORRECT_ANSWER_REQUIRED";
    public static final String INVALID_CORRECT_ANSWER_FORMAT = "INVALID_CORRECT_ANSWER_FORMAT";
    public static final String REFERENCE_ANSWER_REQUIRED = "REFERENCE_ANSWER_REQUIRED";
    public static final String INVALID_QUESTION_STATUS_TRANSITION = "INVALID_QUESTION_STATUS_TRANSITION";
    public static final String QUESTION_REJECTION_REASON_REQUIRED = "Question rejection reason is required";
    public static final String QUESTION_VERSION_CONFLICT = "QUESTION_VERSION_CONFLICT";

    public static final String ACADEMIC_DRAFT_WRITE_REQUIRED =
            "Only academic staff, academic managers, or platform admins may manage academic drafts";
    public static final String ACADEMIC_REVIEW_REQUIRED =
            "Only an academic manager may review another author's academic resource";
    public static final String ACADEMIC_PUBLISH_REQUIRED =
            "Only an academic manager may publish another author's academic resource";
    public static final String ACADEMIC_SELF_APPROVAL_FORBIDDEN =
            "An academic manager cannot approve or publish their own resource";
    public static final String ACADEMIC_ARCHIVE_REQUIRED =
            "Only a platform admin, or an academic manager other than the author, may archive or restore a published question";
    public static final String ACADEMIC_LEGACY_OWNER_REQUIRED =
            "Legacy ownerless academic resources require platform-admin override";
    public static final String AUDIT_CREATED = "CREATED";
    public static final String AUDIT_UPDATED = "UPDATED";
    public static final String AUDIT_AUDIO_VOICE_CHANGED = "AUDIO_VOICE_CHANGED";
    public static final String AUDIT_REVISION_CREATED = "REVISION_CREATED";
    public static final String AUDIT_SUBMITTED = "SUBMITTED_FOR_APPROVAL";
    public static final String AUDIT_APPROVED = "APPROVED";
    public static final String AUDIT_REJECTED = "REJECTED_TO_DRAFT";
    public static final String AUDIT_PUBLISHED = "PUBLISHED";
    public static final String AUDIT_ARCHIVED = "ARCHIVED";
    public static final String AUDIT_UNARCHIVED = "UNARCHIVED";

    /** Audit trail summaries for question lifecycle actions (stored, not shown to end users). */
    public static final String AUDIT_SUMMARY_CREATED = "Created question draft";
    public static final String AUDIT_SUMMARY_UPDATED = "Updated question draft";
    public static final String AUDIT_SUMMARY_AUDIO_VOICE_CHANGED = "Changed the spoken voice %s->%s, audio %s->%s";
    public static final String AUDIT_SUMMARY_AVAILABILITY_CHANGED =
            "; availability exam %s->%s, practice %s->%s";
    public static final String AUDIT_SUMMARY_REVISION_CREATED = "Created question revision %d";
    public static final String AUDIT_SUMMARY_SUBMITTED = "Submitted question for approval";
    public static final String AUDIT_SUMMARY_APPROVED = "Approved question";
    public static final String AUDIT_SUMMARY_REJECTED = "Rejected question: %s";
    public static final String AUDIT_SUMMARY_PUBLISHED = "Published question";
    public static final String AUDIT_SUMMARY_ARCHIVED = "Archived question";
    public static final String AUDIT_SUMMARY_UNARCHIVED = "Restored question to draft";
    public static final String AUDIT_UNKNOWN_AGGREGATE = "unknown";
    public static final int AUDIT_SUMMARY_MAX_LENGTH = 500;

    public static final String OPTION_TEXT_REQUIRED = "Option text is required";
    public static final String TASK_TYPE_REQUIRED = "Task type is required";
    public static final String TASK_SKILL_MAPPING_LOAD_FAILED = "Failed to load task-skill mapping from %s";

    /** A deleted question keeps its prompt files this long, so a deletion made by mistake can still be undone. */
    public static final java.time.Duration DELETED_QUESTION_MEDIA_RETENTION = java.time.Duration.ofDays(30);

    private ItembankConstants() {
    }
}
