package com.pte.billing.internal.constant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-01: the answer-save grace period after an attempt's end time is a catalogued, editable setting (default 120 s). */
class PlatformSettingCatalogExamGraceTest {

    @Test
    void theAnswerGraceSettingIsCataloguedInSecondsWithA120SecondDefault() {
        PlatformSettingCatalog.Definition definition = PlatformSettingCatalog.find("exam_answer_grace_seconds");

        assertThat(definition).as("exam_answer_grace_seconds must be in the catalog").isNotNull();
        assertThat(definition.defaultValue()).isEqualTo("120");
        assertThat(definition.unit()).isEqualTo("seconds");
        assertThat(definition.editable()).isTrue();
        assertThat(definition.minimum()).isNotNull().isGreaterThanOrEqualTo(0);
    }
}
