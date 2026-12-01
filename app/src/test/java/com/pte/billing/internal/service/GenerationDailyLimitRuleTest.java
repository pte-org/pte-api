package com.pte.billing.internal.service;

import com.pte.billing.internal.constant.BillingConstants;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerationDailyLimitRuleTest {

    private static final String USER = "question_generation_max_items_per_user_per_day";
    private static final String GLOBAL = "question_generation_max_items_per_day";
    private static final Function<String, String> STORED = Map.of(USER, "1000", GLOBAL, "300")::get;

    @Test
    void aPerAdminLimitAboveThePlatformsIsRefused() {
        assertThatThrownBy(() -> GenerationDailyLimitRule.check(Map.of(USER, "400"), STORED))
                .hasMessageContaining(BillingConstants.GENERATION_USER_LIMIT_ABOVE_GLOBAL);
        // Lowering the platform's limit under the stored per-admin one is refused the same way.
        assertThatThrownBy(() -> GenerationDailyLimitRule.check(Map.of(GLOBAL, "50"), key -> "100"))
                .hasMessageContaining(BillingConstants.GENERATION_USER_LIMIT_ABOVE_GLOBAL);
    }

    @Test
    void equalLimitsUnlimitedSidesAndOtherSettingsPass() {
        assertThatCode(() -> GenerationDailyLimitRule.check(Map.of(USER, "300"), STORED)).doesNotThrowAnyException();
        assertThatCode(() -> GenerationDailyLimitRule.check(Map.of(GLOBAL, "0"), STORED)).doesNotThrowAnyException();
        assertThatCode(() -> GenerationDailyLimitRule.check(Map.of(USER, "0"), STORED)).doesNotThrowAnyException();
        // The stored 1000 / 300 predates the rule: saving another setting is not blocked by it.
        assertThatCode(() -> GenerationDailyLimitRule.check(Map.of("chat_daily_limit", "5"), STORED))
                .doesNotThrowAnyException();
    }
}
