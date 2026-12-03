package com.pte.billing.internal.service;

import com.pte.billing.internal.constant.BillingConstants;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerationConcurrencyRuleTest {

    private static final String PER_BATCH = "question_generation_max_concurrent_jobs_per_batch";
    private static final String PLATFORM = "question_generation_max_concurrent_jobs";
    private static final Function<String, String> STORED = Map.of(PER_BATCH, "3", PLATFORM, "6")::get;

    @Test
    void aBatchAboveThePlatformIsRefused() {
        assertThatThrownBy(() -> GenerationConcurrencyRule.check(Map.of(PER_BATCH, "7"), STORED))
                .hasMessageContaining(BillingConstants.GENERATION_BATCH_CONCURRENCY_ABOVE_PLATFORM);
        // Lowering the platform under the stored per-batch value is refused the same way.
        assertThatThrownBy(() -> GenerationConcurrencyRule.check(Map.of(PLATFORM, "2"), STORED))
                .hasMessageContaining(BillingConstants.GENERATION_BATCH_CONCURRENCY_ABOVE_PLATFORM);
    }

    @Test
    void equalValuesBothChangedAndOtherSettingsPass() {
        assertThatCode(() -> GenerationConcurrencyRule.check(Map.of(PER_BATCH, "6"), STORED))
                .doesNotThrowAnyException();
        assertThatCode(() -> GenerationConcurrencyRule.check(Map.of(PER_BATCH, "8", PLATFORM, "8"), STORED))
                .doesNotThrowAnyException();
        // A stored pair that breaks the rule does not block saving another setting.
        assertThatCode(() -> GenerationConcurrencyRule.check(Map.of("chat_daily_limit", "5"), key -> "9"))
                .doesNotThrowAnyException();
    }
}
