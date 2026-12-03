package com.pte.billing.internal.constant;

import java.time.ZoneId;

/** Error codes and validation messages owned by the billing module. */
public final class BillingConstants {

    public static final String LICENSE_CODE_UNIQUE_CONSTRAINT = "uk_license_codes_code";
    public static final String LICENSE_ISSUE_KEY_SEPARATOR = ":";
    public static final String LICENSE_ISSUE_RESULT_FIELD = "licenseCodePublicId";
    public static final String LICENSE_CODE_IDEMPOTENCY_KEY_REQUIRED = "LICENSE_CODE_IDEMPOTENCY_KEY_REQUIRED";
    public static final String LICENSE_CODE_IDEMPOTENCY_KEY_INVALID = "LICENSE_CODE_IDEMPOTENCY_KEY_INVALID";
    public static final String LICENSE_CODE_IDEMPOTENCY_KEY_REQUIRED_MESSAGE = "Reload this page before issuing a license code.";
    public static final String LICENSE_CODE_IDEMPOTENCY_KEY_INVALID_MESSAGE = "Idempotency-Key must be a UUID. Reload this page and try again.";
    public static final String LICENSE_CODE_IDEMPOTENCY_KEY_REUSED = "LICENSE_CODE_IDEMPOTENCY_KEY_REUSED";
    public static final String LICENSE_CODE_ISSUE_RESULT_MISSING = "LICENSE_CODE_ISSUE_RESULT_MISSING";
    public static final String LICENSE_CODE_ISSUE_RETRYABLE = "LICENSE_CODE_ISSUE_RETRYABLE";
    public static final String LICENSE_CODE_ISSUE_FAILED = "LICENSE_CODE_ISSUE_FAILED";
    public static final String LICENSE_CODE_EXAM_PLAN_REQUIRED = "LICENSE_CODE_EXAM_PLAN_REQUIRED";
    public static final String LICENSE_CODE_EXPIRY_PRECISION_INVALID = "LICENSE_CODE_EXPIRY_PRECISION_INVALID";

    public static final String PLAN_DELETE_DRAFT_ONLY = "PLAN_DELETE_DRAFT_ONLY";
    public static final String PLAN_HAS_REFERENCES = "PLAN_HAS_REFERENCES";
    public static final String PLAN_HAS_OUTSTANDING_CODES = "PLAN_HAS_OUTSTANDING_CODES";
    public static final String PLAN_MUST_BE_ACTIVE_TO_ARCHIVE = "PLAN_MUST_BE_ACTIVE_TO_ARCHIVE";
    public static final String PLAN_ACTIVE_TYPE_IMMUTABLE = "PLAN_ACTIVE_TYPE_IMMUTABLE";
    public static final String PLAN_DELETE_DRAFT_ONLY_MESSAGE = "Only an unused draft plan can be deleted.";
    public static final String PLAN_HAS_REFERENCES_MESSAGE = "This plan has billing history and cannot be deleted.";
    public static final String PLAN_HAS_OUTSTANDING_CODES_MESSAGE = "This plan has unredeemed license codes. Revoke or wait for them to expire before archiving or changing its benefits.";
    public static final String PLAN_MUST_BE_ACTIVE_TO_ARCHIVE_MESSAGE = "Only active plans can be archived. Delete unused drafts instead.";
    public static final String PLAN_ACTIVE_TYPE_IMMUTABLE_MESSAGE = "Create a new plan to change the type of an active plan.";
    public static final String PLAN_AGGREGATE = "Plan";
    public static final String ORDER_AGGREGATE = "Order";
    public static final String SUBSCRIPTION_AGGREGATE = "Subscription";
    public static final String PLAN_DRAFT_DELETED = "PlanDraftDeleted";
    public static final String PLAN_DRAFT_DELETED_SUMMARY = "Unused plan draft removed.";

    public static final String TENANT_APPLICATION_AGGREGATE = "TENANT_APPLICATION";
    public static final String AUDIT_APPLICATION_READ = "READ_APPLICATION";
    public static final String AUDIT_APPLICATION_REVIEW = "REVIEW_APPLICATION";
    public static final String AUDIT_TENANT_DIRECT_ONBOARD = "TENANT_DIRECT_ONBOARD";
    public static final String AUDIT_APPLICATION_APPROVED_SUMMARY = "Approved tenant application";
    public static final String AUDIT_APPLICATION_REJECTED_SUMMARY = "Rejected tenant application";
    public static final String AUDIT_TENANT_LIFECYCLE = "TENANT_LIFECYCLE";
    public static final String AUDIT_PLAN_TRANSITION = "PLAN_TRANSITION";
    public static final String PLAN_CREATED_SUMMARY = "Created plan draft";
    public static final String PLAN_UPDATED_SUMMARY = "Updated plan";
    public static final String PLAN_ACTIVATED_SUMMARY = "Activated plan";
    public static final String PLAN_ARCHIVED_SUMMARY = "Archived plan";
    public static final String AUDIT_LICENSE_ISSUE = "LICENSE_ISSUE";
    public static final String AUDIT_LICENSE_REDEEM = "LICENSE_REDEEM";
    public static final String AUDIT_LICENSE_REVOKE = "LICENSE_REVOKE";
    public static final String AUDIT_ORDER_PAID = "ORDER_PAID";
    public static final String AUDIT_ORDER_PAID_AFTER_CLOSE = "ORDER_PAID_AFTER_CLOSE";
    public static final String AUDIT_ORDER_CANCELLED = "ORDER_CANCELLED";
    public static final java.util.UUID SYSTEM_ACTOR_USER_ID = java.util.UUID.fromString("00000000-0000-0000-0000-000000000000");

    public static final String TENANT_APPLICATION_NOT_FOUND = "TENANT_APPLICATION_NOT_FOUND";
    public static final String TENANT_APPLICATION_INVALID = "TENANT_APPLICATION_INVALID";
    public static final String REQUESTED_CODE_ALREADY_USED = "REQUESTED_CODE_ALREADY_USED";
    public static final String TENANT_NAME_ALREADY_USED = "TENANT_NAME_ALREADY_USED";
    public static final String TENANT_TAX_CODE_ALREADY_USED = "TENANT_TAX_CODE_ALREADY_USED";
    public static final String APPLICATION_EMAIL_ALREADY_PENDING = "APPLICATION_EMAIL_ALREADY_PENDING";
    public static final String APPLICATION_NOT_PENDING = "APPLICATION_NOT_PENDING";
    public static final String PLAN_NOT_FOUND = "PLAN_NOT_FOUND";
    public static final String PLAN_TYPE_INVALID = "PLAN_TYPE_INVALID";
    public static final String PLAN_MUST_BE_DRAFT_TO_ACTIVATE = "PLAN_MUST_BE_DRAFT_TO_ACTIVATE";
    public static final String PLAN_ALREADY_ARCHIVED = "PLAN_ALREADY_ARCHIVED";
    public static final String PLAN_ARCHIVED_NOT_EDITABLE = "PLAN_ARCHIVED_NOT_EDITABLE";
    public static final String PLAN_VERSION_CONFLICT = "PLAN_VERSION_CONFLICT";
    public static final String PLATFORM_SETTING_NOT_FOUND = "PLATFORM_SETTING_NOT_FOUND";
    public static final String PLATFORM_SETTING_INVALID = "PLATFORM_SETTING_INVALID";
    public static final String SUBSCRIPTION_TENANT_REQUIRED = "SUBSCRIPTION_TENANT_REQUIRED";
    public static final String SUBSCRIPTION_PLAN_REQUIRED = "SUBSCRIPTION_PLAN_REQUIRED";
    public static final String SUBSCRIPTION_SOURCE_REQUIRED = "SUBSCRIPTION_SOURCE_REQUIRED";
    public static final String SUBSCRIPTION_PLAN_TYPE_INVALID = "SUBSCRIPTION_PLAN_TYPE_INVALID";
    public static final String SUBSCRIPTION_PLAN_NOT_ACTIVE = "SUBSCRIPTION_PLAN_NOT_ACTIVE";
    public static final String SUBSCRIPTION_EXAM_FIELDS_INVALID = "SUBSCRIPTION_EXAM_FIELDS_INVALID";
    public static final String SUBSCRIPTION_CAPACITY_FIELDS_INVALID = "SUBSCRIPTION_CAPACITY_FIELDS_INVALID";
    public static final String SUBSCRIPTION_NOT_FOUND = "SUBSCRIPTION_NOT_FOUND";
    public static final String SUBSCRIPTION_START_OUT_OF_RANGE = "SUBSCRIPTION_START_OUT_OF_RANGE";
    /** Contract start dates are calendar days in Vietnam. */
    public static final ZoneId CONTRACT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final int GRANT_MAX_START_MONTHS = 6;
    public static final String LICENSE_GRANT_KEY_PREFIX = "grant:";
    public static final String LICENSE_GRANT_TENANT_REQUIRED = "LICENSE_GRANT_TENANT_REQUIRED";
    public static final String LICENSE_GRANT_TENANT_NOT_ACTIVE = "LICENSE_GRANT_TENANT_NOT_ACTIVE";
    public static final String LICENSE_GRANT_CONTRACT_REQUIRED = "LICENSE_GRANT_CONTRACT_REQUIRED";
    public static final String LICENSE_GRANT_CONTRACT_TOO_LONG = "LICENSE_GRANT_CONTRACT_TOO_LONG";
    public static final String LICENSE_GRANT_NOTE_TOO_LONG = "LICENSE_GRANT_NOTE_TOO_LONG";
    public static final String AUDIT_LICENSE_GRANT = "LICENSE_GRANT";
    /** Never includes the bearer code. */
    public static final String LICENSE_GRANT_AUDIT_SUMMARY = "Granted plan %2$s to tenant %1$s under contract %3$s starting %4$s";
    public static final String LICENSE_KEY_REVEAL_INVALID_PASSWORD = "LICENSE_KEY_REVEAL_INVALID_PASSWORD";
    public static final String LICENSE_KEY_GENERATION_FAILED = "LICENSE_KEY_GENERATION_FAILED";
    public static final String ORDER_TENANT_REQUIRED = "ORDER_TENANT_REQUIRED";
    public static final String ORDER_PLAN_REQUIRED = "ORDER_PLAN_REQUIRED";
    public static final String ORDER_NOT_FOUND = "ORDER_NOT_FOUND";
    public static final String ORDER_PLAN_NOT_ACTIVE = "ORDER_PLAN_NOT_ACTIVE";
    public static final String ORDER_PENDING_EXISTS = "ORDER_PENDING_EXISTS";
    public static final String ORDER_NOT_CANCELLABLE = "ORDER_NOT_CANCELLABLE";
    public static final String ORDER_AMOUNT_INVALID = "ORDER_AMOUNT_INVALID";
    public static final String ORDER_CURRENCY_UNSUPPORTED = "ORDER_CURRENCY_UNSUPPORTED";
    public static final String PAYOS_CLIENT_ID_REQUIRED = "PAYOS_CLIENT_ID_REQUIRED";
    public static final String PAYOS_API_KEY_REQUIRED = "PAYOS_API_KEY_REQUIRED";
    public static final String PAYOS_CHECKSUM_KEY_REQUIRED = "PAYOS_CHECKSUM_KEY_REQUIRED";
    public static final String PAYOS_BASE_URL_REQUIRED = "PAYOS_BASE_URL_REQUIRED";
    public static final String PAYOS_RETURN_URL_REQUIRED = "PAYOS_RETURN_URL_REQUIRED";
    public static final String PAYOS_CANCEL_URL_REQUIRED = "PAYOS_CANCEL_URL_REQUIRED";
    public static final String PAYOS_TIMEOUT_INVALID = "PAYOS_TIMEOUT_INVALID";
    public static final String PAYOS_REQUEST_FAILED = "PAYOS_REQUEST_FAILED";
    public static final String PAYOS_RESPONSE_INVALID = "PAYOS_RESPONSE_INVALID";
    public static final String PAYOS_SIGNATURE_INVALID = "PAYOS_SIGNATURE_INVALID";
    public static final String PAYOS_WEBHOOK_INVALID = "PAYOS_WEBHOOK_INVALID";
    public static final String PAYOS_ORDER_NOT_FOUND = "PAYOS_ORDER_NOT_FOUND";
    public static final String PAYOS_ORDER_AMOUNT_MISMATCH = "PAYOS_ORDER_AMOUNT_MISMATCH";
    public static final String PAYOS_ORDER_CURRENCY_MISMATCH = "PAYOS_ORDER_CURRENCY_MISMATCH";
    public static final String PAYOS_CANCELLATION_FAILED = "PAYOS_CANCELLATION_FAILED";
    public static final String LICENSE_CODE_REQUIRED = "LICENSE_CODE_REQUIRED";
    public static final String LICENSE_CODE_NOT_FOUND = "LICENSE_CODE_NOT_FOUND";
    public static final String LICENSE_CODE_PLAN_REQUIRED = "LICENSE_CODE_PLAN_REQUIRED";
    public static final String LICENSE_CODE_AGGREGATE = "LicenseCode";
    public static final String LICENSE_CODE_ISSUE_AUDIT_SUMMARY = "Issued masked license code";
    public static final String LICENSE_CODE_PLAN_NOT_ACTIVE = "LICENSE_CODE_PLAN_NOT_ACTIVE";
    public static final String LICENSE_CODE_EXPIRY_INVALID = "LICENSE_CODE_EXPIRY_INVALID";
    public static final String LICENSE_CODE_REVOKE_REASON_REQUIRED = "LICENSE_CODE_REVOKE_REASON_REQUIRED";
    public static final String LICENSE_CODE_REVOKE_REASON_MAX = "LICENSE_CODE_REVOKE_REASON_MAX";
    public static final String LICENSE_CODE_REVOKED = "LICENSE_CODE_REVOKED";
    public static final String LICENSE_CODE_ALREADY_REDEEMED = "LICENSE_CODE_ALREADY_REDEEMED";
    public static final String LICENSE_CODE_EXPIRED = "LICENSE_CODE_EXPIRED";
    public static final String LICENSE_CODE_NOT_REDEEMABLE = "LICENSE_CODE_NOT_REDEEMABLE";
    public static final String LICENSE_CODE_ALREADY_REVOKED = "LICENSE_CODE_ALREADY_REVOKED";
    public static final String LICENSE_CODE_NOT_REVOCABLE = "LICENSE_CODE_NOT_REVOCABLE";
    public static final String LICENSE_CODE_TENANT_REQUIRED = "LICENSE_CODE_TENANT_REQUIRED";
    public static final String LICENSE_CODE_PLATFORM_ADMIN_REQUIRED = "LICENSE_CODE_PLATFORM_ADMIN_REQUIRED";
    public static final String LICENSE_CODE_PLATFORM_OPERATION_REQUIRED = "LICENSE_CODE_PLATFORM_OPERATION_REQUIRED";
    public static final String LICENSE_CODE_HOST_ADMIN_REQUIRED = "LICENSE_CODE_HOST_ADMIN_REQUIRED";
    public static final String LICENSE_CODE_GENERATION_FAILED = "LICENSE_CODE_GENERATION_FAILED";
    public static final String LICENSE_CODE_SUBSCRIPTION_NOT_FOUND = "LICENSE_CODE_SUBSCRIPTION_NOT_FOUND";
    public static final String LICENSE_CODE_REVOKE_SCOPE_CHANGED = "LICENSE_CODE_REVOKE_SCOPE_CHANGED";
    public static final String LICENSE_CODE_REVOKE_PREVIEW_EXPIRED = "LICENSE_CODE_REVOKE_PREVIEW_EXPIRED";
    public static final String LICENSE_CODE_REVOKE_CONFIRMATION_REQUIRED =
            "LICENSE_CODE_REVOKE_CONFIRMATION_REQUIRED";
    public static final String LICENSE_CODE_REVOKE_CAPACITY_UNSUPPORTED =
            "LICENSE_CODE_REVOKE_CAPACITY_UNSUPPORTED";
    public static final String LICENSE_CODE_REVOKE_TENANT_MISMATCH =
            "LICENSE_CODE_REVOKE_TENANT_MISMATCH";
    public static final String LICENSE_CODE_REVOKE_IMPACT_UNAVAILABLE =
            "LICENSE_CODE_REVOKE_IMPACT_UNAVAILABLE";
    public static final String LICENSE_CODE_LEGACY_LIST_ENDPOINT =
            "LICENSE_CODE_LEGACY_LIST_ENDPOINT";
    public static final String LICENSE_CODE_LEGACY_LIST_ENDPOINT_MESSAGE =
            "Update the admin portal to use the bounded license-code view.";
    public static final String LICENSE_CODE_STATUS_INVALID = "LICENSE_CODE_STATUS_INVALID";
    public static final String LICENSE_CODE_PAGE_INVALID = "LICENSE_CODE_PAGE_INVALID";
    public static final String LICENSE_CODE_PAGE_SIZE_INVALID = "LICENSE_CODE_PAGE_SIZE_INVALID";
    public static final String LICENSE_CODE_LOOKUP_NOT_FOUND = "LICENSE_CODE_LOOKUP_NOT_FOUND";
    public static final String LICENSE_CODE_REVEAL_AUDIT = "LicenseCodeRevealed";
    public static final String LICENSE_CODE_REVEAL_AUDIT_SUMMARY = "License bearer revealed by an authorized platform administrator.";

    public static final int DEFAULT_PENDING_ORDER_TTL_HOURS = 24;
    public static final int DEFAULT_PAYMENT_LINK_TTL_HOURS = 24;
    public static final String PAYOS_PAYMENT_SUCCESS_CODE = "00";
    public static final String PAYOS_CURRENCY = "VND";
    public static final String PAYOS_EXPIRATION_CANCELLATION_REASON = "Payment link expired";
    public static final int DEFAULT_LICENSE_CODE_REDEEM_RATE_PER_SECOND = 5;
    public static final int MAX_STUDENT_COUNT = 2_000;

    public static final String FREE_STUDENT_LIMIT_SETTING_KEY = "free_student_limit";
    public static final int DEFAULT_TENANT_APPLICATION_RESPONSE_SLA_HOURS = 72;
    public static final String TENANT_APPLICATION_RESPONSE_SLA_HOURS_SETTING_KEY =
            "tenant_application_response_sla_hours";
    public static final String ORDER_PENDING_TTL_MINUTES_SETTING_KEY = "order_pending_ttl_minutes";
    public static final String SUSPENSION_DEFAULT_DAYS_SETTING_KEY = "suspension_default_days";
    public static final String EXAM_ANSWER_GRACE_SECONDS_SETTING_KEY = "exam_answer_grace_seconds";
    /** Role carried by the audit actor of system-triggered changes such as a PayOS confirmation. */
    public static final String SYSTEM_ACTOR_ROLE = "SYSTEM";
    public static final String AUDIT_SUMMARY_ORDER_PAID = "Payment received and processed";
    public static final String AUDIT_SUMMARY_ORDER_PAID_NOT_ACTIVATED = "Payment received but plan not activated: ";
    public static final String AUDIT_SUMMARY_ORDER_PAID_AFTER_CLOSE = "Payment received after order closed: ";
    public static final String AUDIT_SUMMARY_ORDER_CANCELLED = "Order cancelled by host";
    public static final String AUDIT_SUMMARY_LICENSE_REDEEMED = "License code redeemed";
    public static final String AUDIT_SUMMARY_LICENSE_REVOKED = "License code revoked: ";
    public static final String AI_QUESTION_GENERATION_ENABLED_SETTING_KEY = "ai_question_generation_enabled";
    public static final String AI_EXAM_SCORING_ENABLED_SETTING_KEY = "ai_exam_scoring_enabled";
    public static final String AI_PRACTICE_SCORING_ENABLED_SETTING_KEY = "ai_practice_scoring_enabled";
    public static final String AI_CHAT_ENABLED_SETTING_KEY = "ai_chat_enabled";
    public static final String PRACTICE_SCORING_RATE_LIMIT_SETTING_KEY = "practice_scoring_rate_limit_per_minute";
    public static final String CHAT_DAILY_LIMIT_SETTING_KEY = "chat_daily_limit";
    public static final String AI_PICTURE_GENERATION_ENABLED_SETTING_KEY = "ai_picture_generation_enabled";
    public static final String PRACTICE_SCORING_MAX_RETRIES_SETTING_KEY = "practice_scoring_max_retries";
    /** Deployment flags that must also be on: provider keys and models are configured there, not in settings. */
    public static final String QUESTION_GENERATION_ENV_FLAG = "itembank.generation.enabled";
    public static final String CHAT_AI_ENV_FLAG = "chat.ai.enabled";
    public static final String PLATFORM_SETTING_AGGREGATE = "PlatformSetting";
    public static final String PLATFORM_SETTING_UPDATED = "PLATFORM_SETTING_UPDATED";
    public static final String PLATFORM_SETTING_KEY_UNSUPPORTED = "PLATFORM_SETTING_KEY_UNSUPPORTED";
    public static final String PLATFORM_SETTING_VALUE_INVALID = "PLATFORM_SETTING_VALUE_INVALID";
    public static final String PLATFORM_SETTING_BATCH_REQUIRED = "At least one platform setting is required";
    public static final String PLATFORM_SETTING_BATCH_MAX =
            "A platform setting batch must contain at most 20 values";
    public static final String PLATFORM_SETTING_BATCH_DUPLICATE = "PLATFORM_SETTING_BATCH_DUPLICATE";
    public static final String GENERATION_USER_LIMIT_ABOVE_GLOBAL = "GENERATION_USER_LIMIT_ABOVE_GLOBAL";
    public static final String GENERATION_BATCH_CONCURRENCY_ABOVE_PLATFORM =
            "GENERATION_BATCH_CONCURRENCY_ABOVE_PLATFORM";
    public static final int MAX_PLATFORM_SETTING_BATCH_SIZE = 20;

    public static final String ORG_NAME_REQUIRED = "Organization name is required";
    public static final String ORG_TYPE_REQUIRED = "Organization type is required";
    public static final String REQUESTED_CODE_REQUIRED = "Requested code is required";
    public static final String REQUESTED_CODE_INVALID =
            "Requested code must be 3-32 lowercase letters, digits, or hyphens";
    public static final String CONTACT_EMAIL_REQUIRED = "Contact email is required";
    public static final String CONTACT_EMAIL_INVALID = "Contact email must be valid";
    public static final String TAX_CODE_REQUIRED = "Tax code is required";
    public static final String TAX_CODE_MAX = "Tax code must be at most 64 characters";
    public static final String REJECT_REASON_REQUIRED = "Reject reason is required";
    public static final String REJECT_REASON_MAX = "Reject reason must be at most 500 characters";
    public static final String ORG_NAME_MAX = "Organization name must be at most 255 characters";
    public static final String ORG_TYPE_MAX = "Organization type must be at most 255 characters";
    public static final String CONTACT_EMAIL_MAX = "Contact email must be at most 255 characters";
    public static final String CONTACT_PHONE_MAX = "Contact phone must be at most 255 characters";
    public static final String PLAN_NAME_REQUIRED = "Plan name is required";
    public static final String PLAN_NAME_MAX = "Plan name must be at most 255 characters";
    public static final String PLAN_PRICE_REQUIRED = "Plan price is required";
    public static final String PLAN_PRICE_NON_NEGATIVE = "Plan price must not be negative";
    public static final String PLAN_PRICE_PRECISION_INVALID =
            "Plan price must have at most 17 integer digits and 2 decimal places";
    public static final String PLAN_CURRENCY_REQUIRED = "Plan currency is required";
    public static final String PLAN_CURRENCY_INVALID = "Plan currency must be VND";
    public static final String PLAN_VERSION_REQUIRED = "Plan version is required";
    public static final String PLAN_VERSION_INVALID = "Plan version must be a non-negative integer";
    public static final String PLAN_VERSION_CONFLICT_MESSAGE = "This plan changed while you were editing. Reload it and try again.";
    public static final String PLAN_TYPE_REQUIRED = "Plan type is required";
    public static final String PLAN_DESCRIPTION_MAX = "Plan description must be at most 255 characters";
    public static final String EXAM_DURATION_REQUIRED = "EXAM_PACKAGE requires durationDays > 0";
    public static final String EXAM_DURATION_LIMIT_EXCEEDED = "durationDays must not exceed 3650";
    public static final String EXAM_MAX_STUDENTS_REQUIRED =
            "EXAM_PACKAGE requires maxStudentsPerSession > 0";
    public static final String EXAM_MAX_STUDENTS_LIMIT_EXCEEDED =
            "maxStudentsPerSession must not exceed " + MAX_STUDENT_COUNT;
    public static final String EXAM_EXTRA_STUDENT_SLOTS_FORBIDDEN =
            "EXAM_PACKAGE must not set extraStudentSlots";
    public static final String CAPACITY_EXTRA_STUDENTS_REQUIRED =
            "STUDENT_CAPACITY requires extraStudentSlots > 0";
    public static final String CAPACITY_EXTRA_STUDENTS_LIMIT_EXCEEDED =
            "extraStudentSlots must not exceed " + MAX_STUDENT_COUNT;
    public static final String CAPACITY_DURATION_FORBIDDEN =
            "STUDENT_CAPACITY must not set durationDays";
    public static final String CAPACITY_MAX_STUDENTS_FORBIDDEN =
            "STUDENT_CAPACITY must not set maxStudentsPerSession";
    public static final String SETTING_KEY_REQUIRED = "Setting key is required";
    public static final String SETTING_KEY_MAX = "Setting key must be at most 100 characters";
    public static final String SETTING_VALUE_REQUIRED = "Setting value is required";
    public static final String SETTING_VALUE_MAX = "Setting value must be at most 255 characters";
    public static final String SETTING_DESCRIPTION_MAX = "Setting description must be at most 255 characters";
    public static final String PASSWORD_REQUIRED = "Password is required";

    public static final String APPLICATION_QUESTION_AGGREGATE = "APPLICATION_QUESTION";
    public static final String APPLICATION_QUESTION_NOT_FOUND = "APPLICATION_QUESTION_NOT_FOUND";
    public static final String APPLICATION_QUESTION_INVALID = "APPLICATION_QUESTION_INVALID";
    public static final String APPLICATION_QUESTION_LIMIT_REACHED = "APPLICATION_QUESTION_LIMIT_REACHED";
    public static final int MAX_ACTIVE_APPLICATION_QUESTIONS = 10;
    public static final String APPLICATION_QUESTION_LIMIT_MESSAGE = "At most 10 application questions can be active at once";
    public static final String APPLICATION_QUESTION_RANGE_MESSAGE = "The minimum must not be greater than the maximum";
    public static final String APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE = "Only a number question can have a minimum or maximum";
    public static final String APPLICATION_QUESTION_CREATED_SUMMARY = "Created application question";
    public static final String APPLICATION_QUESTION_UPDATED_SUMMARY = "Updated application question";
    public static final String APPLICATION_QUESTION_MOVED_SUMMARY = "Reordered application question";
    public static final String APPLICATION_QUESTION_DELETED_SUMMARY = "Deleted application question";
    public static final String AUDIT_APPLICATION_QUESTION_CREATE = "CREATE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_UPDATE = "UPDATE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_MOVE = "MOVE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_DELETE = "DELETE_APPLICATION_QUESTION";
    public static final String QUESTION_PROMPT_VI_REQUIRED = "Vietnamese question text is required";
    public static final String QUESTION_PROMPT_EN_REQUIRED = "English question text is required";
    public static final String QUESTION_PROMPT_MAX = "Question text must be at most 500 characters";
    public static final String OPTION_LABEL_REQUIRED = "Every option needs a label in both languages";
    public static final String OPTION_LABEL_MAX = "An option label must be at most 80 characters";
    public static final String OPTION_VALUE_INVALID = "An option value may only use letters, digits, dot, dash and underscore (up to 40)";
    public static final String OPTIONS_COUNT_MESSAGE = "A single-choice question needs between 2 and 10 options";
    public static final String OPTION_DUPLICATE_MESSAGE = "Two options share the same value";
    public static final int OPTIONS_MIN = 2;
    public static final int OPTIONS_MAX = 10;
    public static final int OPTION_VALUE_GENERATED_LENGTH = 8;
    public static final String ANSWER_REASON_INVALID_CHOICE = "INVALID_CHOICE";
    public static final String QUESTION_TYPE_REQUIRED = "Question type is required";
    public static final String QUESTION_DIRECTION_REQUIRED = "Direction is required";

    public static final String QUESTION_ID_REQUIRED = "Question id is required";
    public static final String APPLICATION_ANSWER_INVALID = "APPLICATION_ANSWER_INVALID";
    public static final String ANSWER_REASON_REQUIRED = "REQUIRED";
    public static final String ANSWER_REASON_TOO_LONG = "TOO_LONG";
    public static final String ANSWER_REASON_NOT_A_NUMBER = "NOT_A_NUMBER";
    public static final String ANSWER_REASON_OUT_OF_RANGE = "OUT_OF_RANGE";
    public static final String ANSWER_REASON_INVALID_YEAR = "INVALID_YEAR";
    public static final String ANSWER_REASON_INVALID_URL = "INVALID_URL";
    public static final String ANSWER_REASON_UNKNOWN_QUESTION = "UNKNOWN_QUESTION";
    public static final String ANSWER_FIELD_QUESTION_ID = "questionId";
    public static final String ANSWER_FIELD_REASON = "reason";
    public static final int ANSWER_TEXT_MAX = 500;
    public static final int ANSWER_LONG_TEXT_MAX = 2000;
    public static final int ANSWER_URL_MAX = 500;
    public static final int ANSWER_MIN_YEAR = 1900;
    public static final int ANSWERS_MAX = 20;
    public static final String ANSWER_VALUE_MAX = "Answer must be at most 2000 characters";
    public static final String ANSWERS_TOO_MANY = "Too many answers";
    public static final String PROVINCE_REQUIRED = "Province or city is required";
    public static final String WARD_REQUIRED = "Ward or commune is required";
    public static final String ADDRESS_REQUIRED = "Street address is required";
    public static final String ADDRESS_MAX = "Street address must be at most 255 characters";
    public static final String LOCATION_CODE_MAX = "Location code must be at most 16 characters";

    private BillingConstants() {
    }
}
