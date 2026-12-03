package com.pte.billing.internal.service;

import com.pte.billing.QuestionGenerationLimit;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.exception.setting.PlatformSettingValidationException;

import java.util.Map;
import java.util.function.Function;

/**
 * The parallel runs of one batch may not exceed the platform's: above it, the batch could never run that many and
 * only misleads. Checked only when a save touches one of the two settings, so a stored pair that predates the rule
 * does not block saving the other settings.
 */
final class GenerationConcurrencyRule {

    private static final String PER_BATCH = QuestionGenerationLimit.CONCURRENT_JOBS_PER_BATCH.key();
    private static final String PLATFORM = QuestionGenerationLimit.CONCURRENT_JOBS.key();

    private GenerationConcurrencyRule() {
    }

    /** @param changes the values being saved; @param stored reads a value already saved. */
    static void check(Map<String, String> changes, Function<String, String> stored) {
        if (!changes.containsKey(PER_BATCH) && !changes.containsKey(PLATFORM)) {
            return;
        }
        int perBatch = Integer.parseInt(changes.containsKey(PER_BATCH) ? changes.get(PER_BATCH)
                : stored.apply(PER_BATCH));
        int platform = Integer.parseInt(changes.containsKey(PLATFORM) ? changes.get(PLATFORM)
                : stored.apply(PLATFORM));
        if (perBatch > platform) {
            throw new PlatformSettingValidationException(BillingConstants.GENERATION_BATCH_CONCURRENCY_ABOVE_PLATFORM);
        }
    }
}
