package com.pte.itembank.internal.generation.config;

import com.pte.billing.QuestionGenerationLimit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BatchGenerationSettingsTest {

    private static QuestionGenerationProperties bind(Map<String, String> values) {
        Binder binder = new Binder(new MapConfigurationPropertySource(values));
        QuestionGenerationProperties properties = new QuestionGenerationProperties();
        binder.bind("itembank.generation", Bindable.ofInstance(properties));
        return properties;
    }

    @Test
    void batchAndPictureAreOffByDefault() {
        QuestionGenerationProperties properties = bind(Map.of());

        assertThat(properties.isBatchEnabled()).isFalse();
        assertThat(properties.isPictureEnabled()).isFalse();
    }

    @Test
    void theFlagsBindFromConfiguration() {
        QuestionGenerationProperties properties = bind(Map.of(
                "itembank.generation.batch-enabled", "true",
                "itembank.generation.picture-enabled", "true"));

        assertThat(properties.isBatchEnabled()).isTrue();
        assertThat(properties.isPictureEnabled()).isTrue();
    }

    @Test
    void aBatchHasNoSizeSettingOfItsOwn() {
        assertThat(QuestionGenerationLimit.values())
                .extracting(QuestionGenerationLimit::key)
                .doesNotContain("question_generation_max_items_per_batch");
    }
}
