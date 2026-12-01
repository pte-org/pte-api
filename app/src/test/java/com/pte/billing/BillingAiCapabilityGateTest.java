package com.pte.billing;

import com.pte.shared.ai.AiCapability;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FR-10: the effective value is the server (env) flag AND the platform setting. The implementation lives in
 * billing (shared is an OPEN module and must not depend on billing). A setting that cannot be read means enabled.
 */
class BillingAiCapabilityGateTest {

    private final BillingSettingsService settings = mock(BillingSettingsService.class);
    private final MockEnvironment env = new MockEnvironment()
            .withProperty("itembank.generation.enabled", "true")
            .withProperty("chat.ai.enabled", "true");
    private final BillingAiCapabilityGate gate = new BillingAiCapabilityGate(settings, env);

    private void setting(String key, boolean value) {
        when(settings.aiCapabilityEnabled(key)).thenReturn(value);
    }

    @Test
    void envOnAndSettingOnIsEnabled() {
        setting("ai_question_generation_enabled", true);
        setting("ai_chat_enabled", true);

        assertThat(gate.isEnabled(AiCapability.QUESTION_GENERATION)).isTrue();
        assertThat(gate.isEnabled(AiCapability.CHAT)).isTrue();
    }

    @Test
    void envOnAndSettingOffIsDisabled() {
        setting("ai_question_generation_enabled", false);
        setting("ai_chat_enabled", false);

        assertThat(gate.isEnabled(AiCapability.QUESTION_GENERATION)).isFalse();
        assertThat(gate.isEnabled(AiCapability.CHAT)).isFalse();
    }

    @Test
    void envOffAndSettingOnIsDisabled() {
        env.setProperty("itembank.generation.enabled", "false");
        env.setProperty("chat.ai.enabled", "false");
        setting("ai_question_generation_enabled", true);
        setting("ai_chat_enabled", true);

        assertThat(gate.isEnabled(AiCapability.QUESTION_GENERATION)).isFalse();
        assertThat(gate.isEnabled(AiCapability.CHAT)).isFalse();
    }

    @Test
    void scoringCapabilitiesFollowOnlyTheirSetting() {
        setting("ai_exam_scoring_enabled", true);
        setting("ai_practice_scoring_enabled", false);

        assertThat(gate.isEnabled(AiCapability.EXAM_SCORING)).isTrue();
        assertThat(gate.isEnabled(AiCapability.PRACTICE_SCORING)).isFalse();
    }

    @Test
    void aSettingReadFailureNeverDisablesACapability() {
        when(settings.aiCapabilityEnabled("ai_exam_scoring_enabled"))
                .thenThrow(new IllegalStateException("rollback-only stand-in"));

        assertThat(gate.isEnabled(AiCapability.EXAM_SCORING)).isTrue();
    }
}
