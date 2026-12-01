package com.pte.billing.internal.service;

import com.pte.billing.QuestionGenerationLimit;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.exception.setting.PlatformSettingValidationException;

import java.util.Map;
import java.util.function.Function;

/**
 * The per-admin daily question limit may not exceed the platform's: above it, it could never be reached and only
 * misleads. 0 means no limit on either side, so it never conflicts. The rule is checked only when a save touches one
 * of the two limits, so a stored pair that predates it does not block saving the other settings.
 */
final class GenerationDailyLimitRule {

    private static final String USER = QuestionGenerationLimit.ITEMS_PER_USER_PER_DAY.key();
    private static final String GLOBAL = QuestionGenerationLimit.ITEMS_PER_DAY.key();

    private GenerationDailyLimitRule() {
    }

    /** @param changes the values being saved; @param stored reads a value already saved. */
    static void check(Map<String, String> changes, Function<String, String> stored) {
        if (!changes.containsKey(USER) && !changes.containsKey(GLOBAL)) {
            return;
        }
        int perUser = Integer.parseInt(changes.containsKey(USER) ? changes.get(USER) : stored.apply(USER));
        int global = Integer.parseInt(changes.containsKey(GLOBAL) ? changes.get(GLOBAL) : stored.apply(GLOBAL));
        if (perUser > 0 && global > 0 && perUser > global) {
            throw new PlatformSettingValidationException(BillingConstants.GENERATION_USER_LIMIT_ABOVE_GLOBAL);
        }
    }
}
