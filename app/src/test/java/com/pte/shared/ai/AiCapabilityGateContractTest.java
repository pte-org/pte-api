package com.pte.shared.ai;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-10 / H6: the public gate other modules depend on lives in {@code shared}, one capability per AI feature. */
class AiCapabilityGateContractTest {

    @Test
    void thereIsOneCapabilityPerAiFeature() {
        assertThat(Arrays.stream(AiCapability.values()).map(Enum::name))
                .containsExactlyInAnyOrder("QUESTION_GENERATION", "EXAM_SCORING", "PRACTICE_SCORING", "CHAT");
    }

    @Test
    void theGateAnswersWhetherACapabilityIsEnabled() throws NoSuchMethodException {
        Method method = AiCapabilityGate.class.getMethod("isEnabled", AiCapability.class);

        assertThat(AiCapabilityGate.class.isInterface()).isTrue();
        assertThat(method.getReturnType()).isEqualTo(boolean.class);
    }
}
