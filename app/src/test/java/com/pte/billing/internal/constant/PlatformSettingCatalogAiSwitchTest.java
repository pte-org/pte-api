package com.pte.billing.internal.constant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-10: four boolean AI switches (default on) and two practice scoring limits are catalogued and editable. */
class PlatformSettingCatalogAiSwitchTest {

    @ParameterizedTest
    @ValueSource(strings = {"ai_question_generation_enabled", "ai_exam_scoring_enabled",
            "ai_practice_scoring_enabled", "ai_chat_enabled"})
    void eachAiSwitchIsAnEditableBooleanDefaultingToOn(String key) {
        PlatformSettingCatalog.Definition definition = PlatformSettingCatalog.find(key);

        assertThat(definition).as(key).isNotNull();
        assertThat(definition.type()).isEqualTo("BOOLEAN");
        assertThat(definition.category()).isEqualTo(PlatformSettingCatalog.CATEGORY_AI);
        assertThat(definition.defaultValue()).isEqualTo("true");
        assertThat(definition.editable()).isTrue();
        assertThat(definition.requiresRestart()).isFalse();
    }

    @Test
    void practiceRateLimitDefaultsToTheYmlValueAndMustStayPositive() {
        PlatformSettingCatalog.Definition definition =
                PlatformSettingCatalog.find("practice_scoring_rate_limit_per_minute");

        assertThat(definition).isNotNull();
        assertThat(definition.type()).isEqualTo(PlatformSettingCatalog.TYPE_INTEGER);
        assertThat(definition.defaultValue()).isEqualTo("10");
        assertThat(definition.minimum()).isEqualTo(1);
        assertThat(definition.editable()).isTrue();
    }

    @Test
    void practiceMaxRetriesDefaultsToTheYmlValueAndMayBeZero() {
        PlatformSettingCatalog.Definition definition = PlatformSettingCatalog.find("practice_scoring_max_retries");

        assertThat(definition).isNotNull();
        assertThat(definition.type()).isEqualTo(PlatformSettingCatalog.TYPE_INTEGER);
        assertThat(definition.defaultValue()).isEqualTo("2");
        assertThat(definition.minimum()).isZero();
        assertThat(definition.editable()).isTrue();
    }
}
