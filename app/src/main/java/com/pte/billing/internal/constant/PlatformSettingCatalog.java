package com.pte.billing.internal.constant;

import com.pte.billing.QuestionGenerationLimit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Allowlisted metadata for settings that are safe to expose to platform
 * administrators. Deployment properties and deprecated database rows stay out
 * of this catalog until their runtime semantics are explicitly implemented.
 */
public final class PlatformSettingCatalog {

    public static final String CATEGORY_COMMERCIAL = "COMMERCIAL";
    public static final String CATEGORY_AI = "AI";
    public static final String TYPE_INTEGER = "INTEGER";
    public static final String TYPE_DURATION_HOURS = "DURATION_HOURS";
    public static final String TYPE_BOOLEAN = "BOOLEAN";
    public static final String UNIT_STUDENTS = "students";
    public static final String UNIT_HOURS = "hours";
    public static final String UNIT_MINUTES = "minutes";
    public static final String SCOPE_FUTURE_TENANT_APPROVAL = "FUTURE_TENANT_APPROVAL";
    public static final String SCOPE_FUTURE_APPLICATION_NOTIFICATION = "FUTURE_APPLICATION_NOTIFICATION";
    public static final String SCOPE_NEXT_GENERATED_QUESTION = "NEXT_GENERATED_QUESTION";

    private static final Definition FREE_STUDENT_LIMIT = new Definition(
            BillingConstants.FREE_STUDENT_LIMIT_SETTING_KEY,
            CATEGORY_COMMERCIAL,
            TYPE_INTEGER,
            "50",
            UNIT_STUDENTS,
            0,
            null,
            true,
            false,
            SCOPE_FUTURE_TENANT_APPROVAL,
            "Applies to tenant applications approved after this value is saved.");

    private static final Definition TENANT_APPLICATION_RESPONSE_SLA_HOURS = new Definition(
            BillingConstants.TENANT_APPLICATION_RESPONSE_SLA_HOURS_SETTING_KEY,
            CATEGORY_COMMERCIAL,
            TYPE_DURATION_HOURS,
            String.valueOf(BillingConstants.DEFAULT_TENANT_APPLICATION_RESPONSE_SLA_HOURS),
            UNIT_HOURS,
            1,
            null,
            true,
            false,
            SCOPE_FUTURE_APPLICATION_NOTIFICATION,
            "Applies to application notifications sent after this value is saved.");

    private static final Definition ORDER_PENDING_TTL_MINUTES = new Definition(
            BillingConstants.ORDER_PENDING_TTL_MINUTES_SETTING_KEY,
            CATEGORY_COMMERCIAL,
            TYPE_INTEGER,
            "1440",
            UNIT_MINUTES,
            1,
            null,
            true,
            false,
            "IMMEDIATE_NEXT_SWEEP",
            "Pending orders expire after this duration; applies to orders created after this value is saved.");

    private static final Definition EXAM_ANSWER_GRACE_SECONDS = new Definition(
            BillingConstants.EXAM_ANSWER_GRACE_SECONDS_SETTING_KEY,
            CATEGORY_COMMERCIAL,
            TYPE_INTEGER,
            "120",
            "seconds",
            0,
            null,
            true,
            false,
            "IMMEDIATE_NEXT_SWEEP",
            "Grace period after exam end time before rejecting late answers; applies to exams ending after this value is saved.");

    private static final Definition AI_QUESTION_GENERATION_ENABLED = new Definition(
            "ai_question_generation_enabled",
            CATEGORY_AI,
            TYPE_BOOLEAN,
            "true",
            null,
            null,
            null,
            true,
            false,
            "IMMEDIATE",
            "Enable or disable AI question generation; when disabled, jobs and previews are rejected with AI_GENERATION_DISABLED.");

    private static final Definition AI_EXAM_SCORING_ENABLED = new Definition(
            "ai_exam_scoring_enabled",
            CATEGORY_AI,
            TYPE_BOOLEAN,
            "true",
            null,
            null,
            null,
            true,
            false,
            "IMMEDIATE",
            "Enable or disable AI exam scoring; when disabled, scoring attempts fail with retryable reason.");

    private static final Definition AI_PRACTICE_SCORING_ENABLED = new Definition(
            "ai_practice_scoring_enabled",
            CATEGORY_AI,
            TYPE_BOOLEAN,
            "true",
            null,
            null,
            null,
            true,
            false,
            "IMMEDIATE",
            "Enable or disable AI practice scoring; when disabled, scoring attempts fail with retryable reason.");

    private static final Definition AI_CHAT_ENABLED = new Definition(
            "ai_chat_enabled",
            CATEGORY_AI,
            TYPE_BOOLEAN,
            "true",
            null,
            null,
            null,
            true,
            false,
            "IMMEDIATE",
            "Enable or disable AI chat; when disabled, chat requests return a suspension message and do not consume quota.");

    private static final Definition PRACTICE_SCORING_RATE_LIMIT_PER_MINUTE = new Definition(
            "practice_scoring_rate_limit_per_minute",
            CATEGORY_AI,
            TYPE_INTEGER,
            "10",
            "requests/minute",
            1,
            null,
            true,
            false,
            "IMMEDIATE",
            "Maximum number of practice scores allowed per minute; controls rate limiting for concurrent AI scoring requests.");

    private static final Definition PRACTICE_SCORING_MAX_RETRIES = new Definition(
            "practice_scoring_max_retries",
            CATEGORY_AI,
            TYPE_INTEGER,
            "2",
            "retries",
            0,
            null,
            true,
            false,
            "IMMEDIATE",
            "Maximum number of retry attempts for practice scoring failures; applies to transient AI failures.");

    private static final Definition AI_PICTURE_GENERATION_ENABLED = aiSwitch("ai_picture_generation_enabled",
            "Enable AI-painted Describe Image pictures; charts are drawn either way.");

    /** What happens to a picture that failed every attempt: false asks the person first (the default). */
    private static final Definition GENERATION_IMAGE_FALLBACK_TO_CHART = new Definition(
            "question_generation_image_fallback_to_chart", CATEGORY_AI, TYPE_BOOLEAN, "false", null, null, null, true,
            false, SCOPE_NEXT_GENERATED_QUESTION,
            "When an AI picture fails every attempt: true makes the question again as a chart at once, false asks first; "
                    + "applies to questions started after this value is saved.");

    private static final Definition CHAT_DAILY_LIMIT = new Definition("chat_daily_limit", CATEGORY_AI, TYPE_INTEGER, "20",
            "messages/day", 0, null, true, false, "IMMEDIATE",
            "Chat messages per student per day (0 = unlimited); applies to the next message.");

    private static final List<Definition> ACTIVE_DEFINITIONS = Stream.concat(
            Stream.of(FREE_STUDENT_LIMIT, TENANT_APPLICATION_RESPONSE_SLA_HOURS, ORDER_PENDING_TTL_MINUTES, EXAM_ANSWER_GRACE_SECONDS,
                    AI_QUESTION_GENERATION_ENABLED, AI_EXAM_SCORING_ENABLED, AI_PRACTICE_SCORING_ENABLED, AI_CHAT_ENABLED,
                    PRACTICE_SCORING_RATE_LIMIT_PER_MINUTE, PRACTICE_SCORING_MAX_RETRIES,
                    AI_PICTURE_GENERATION_ENABLED, GENERATION_IMAGE_FALLBACK_TO_CHART, CHAT_DAILY_LIMIT),
            Arrays.stream(QuestionGenerationLimit.values()).map(PlatformSettingCatalog::generationLimit)).toList();

    private static final Map<String, Definition> DEFINITIONS = ACTIVE_DEFINITIONS.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Definition::key, definition -> definition));

    private PlatformSettingCatalog() {
    }

    /** An AI on/off setting shown on the Settings page; it applies to the next call. */
    private static Definition aiSwitch(String key, String impact) {
        return new Definition(key, CATEGORY_AI, TYPE_BOOLEAN, "false", null, null, null, true, false, "IMMEDIATE", impact);
    }

    /** A question generation limit, edited on the AI overview page; it applies to jobs and questions started later. */
    private static Definition generationLimit(QuestionGenerationLimit limit) {
        return new Definition(limit.key(), CATEGORY_AI, TYPE_INTEGER, String.valueOf(limit.defaultValue()), limit.unit(),
                limit.minimum(), limit.maximum(), true, false, SCOPE_NEXT_GENERATED_QUESTION,
                limit.description() + "; applies to jobs started after this value is saved.");
    }

    public static Definition find(String key) {
        return DEFINITIONS.get(key);
    }

    public record Definition(
            String key,
            String category,
            String type,
            String defaultValue,
            String unit,
            Integer minimum,
            Integer maximum,
            boolean editable,
            boolean requiresRestart,
            String scope,
            String impact) {
    }
}
