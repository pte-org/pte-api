package com.pte.itembank.internal.generation.config;

import com.pte.billing.BillingSettingsService;
import com.pte.billing.QuestionGenerationLimit;
import com.pte.itembank.internal.generation.constant.BatchGenerationConstants;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import org.springframework.stereotype.Component;

/**
 * The generation limits in force. A platform admin edits them on the AI overview page (platform settings); until a
 * setting exists, the deployment value ({@code QUESTION_GEN_*}) applies. Read on every use, so a change needs no restart.
 * For the batch size and the two daily limits, exactly {@code 0} means unlimited ({@link #isUnlimited(int)}).
 */
@Component
public class GenerationLimits {

    private static final String PICTURE_SETTING_KEY = "ai_picture_generation_enabled";
    private static final String IMAGE_FALLBACK_SETTING_KEY = "question_generation_image_fallback_to_chart";

    private final BillingSettingsService settings;
    private final QuestionGenerationProperties properties;

    public GenerationLimits(BillingSettingsService settings, QuestionGenerationProperties properties) {
        this.settings = settings;
        this.properties = properties;
    }

    public int maxItemsPerBatch() {
        return value(QuestionGenerationLimit.ITEMS_PER_BATCH, properties.getLimits().getMaxItemsPerBatch());
    }

    public int maxItemsPerUserPerDay() {
        return value(QuestionGenerationLimit.ITEMS_PER_USER_PER_DAY, properties.getLimits().getMaxItemsPerUserPerDay());
    }

    public int maxItemsPerDayGlobal() {
        return value(QuestionGenerationLimit.ITEMS_PER_DAY, properties.getLimits().getMaxItemsPerDayGlobal());
    }

    public int maxConcurrentJobs() {
        return value(QuestionGenerationLimit.CONCURRENT_JOBS, properties.getLimits().getMaxConcurrentJobs());
    }

    /** Jobs of one batch running at once, and the number of jobs each batch row is cut into. */
    public int maxConcurrentJobsPerBatch() {
        return value(QuestionGenerationLimit.CONCURRENT_JOBS_PER_BATCH,
                properties.getLimits().getMaxConcurrentJobsPerBatch());
    }

    public int maxCallsPerItem() {
        return value(QuestionGenerationLimit.CALLS_PER_ITEM, properties.getLimits().getMaxCallsPerItem());
    }

    /** Rounds a question may be written in: its calls over the calls one round may need (the pipeline's rule). */
    public int maxRoundsPerItem() {
        return Math.max(1, maxCallsPerItem() / Math.max(1, properties.getLimits().getMaxCallsPerRound()));
    }

    /** Times an AI picture is painted (provider failures or image-review refusals) before giving up on it. */
    public int maxImageAttempts() {
        return value(QuestionGenerationLimit.IMAGE_ATTEMPTS, properties.getLlm().getImageMaxAttempts());
    }

    /** A picture that failed every attempt is made again as a chart at once; false fails it so the person is asked. */
    public boolean imageFallbackToChart() {
        return settings.aiSwitch(IMAGE_FALLBACK_SETTING_KEY, false);
    }

    /** Hours a paused batch is kept before it is cancelled; 0 (unlimited) keeps it. */
    public int pausedBatchExpiryHours() {
        return value(QuestionGenerationLimit.PAUSED_BATCH_EXPIRY_HOURS,
                properties.getLimits().getPausedBatchExpiryHours());
    }

    /** The batch cap in force: the batch limit, or the hard cap when it is unlimited (0). */
    public int effectiveMaxItemsPerBatch() {
        int configured = maxItemsPerBatch();
        return isUnlimited(configured) ? BatchGenerationConstants.MAX_ITEMS_PER_BATCH_HARD_LIMIT
                : Math.min(configured, BatchGenerationConstants.MAX_ITEMS_PER_BATCH_HARD_LIMIT);
    }

    /** The one "0 = unlimited" rule of generation limits. */
    public static boolean isUnlimited(int limit) {
        return limit == QuestionGenerationConstants.UNLIMITED;
    }

    private int value(QuestionGenerationLimit limit, int fallback) {
        return settings.questionGenerationLimit(limit, fallback);
    }

    /** AI-painted Describe Image pictures are on (admin setting, else the deployment value); off = charts only. */
    public boolean pictureEnabled() {
        return settings.aiSwitch(PICTURE_SETTING_KEY, properties.isPictureEnabled());
    }

    /** Question generation is switched on in this deployment (the admin's AI switch is checked separately). */
    public boolean generationEnabled() {
        return properties.isEnabled();
    }
}
