package com.pte.itembank.internal.generation.llm;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BindingLlmGatewayTest {

    private final Map<AiFeature, AiBinding> bindings = new EnumMap<>(AiFeature.class);
    private final List<String> calls = new ArrayList<>();
    private final List<AiCallMonitor.Outcome> outcomes = new ArrayList<>();
    private final BindingLlmGateway gateway = new BindingLlmGateway(feature -> Optional.ofNullable(bindings.get(feature)),
            (feature, outcome, code) -> outcomes.add(outcome), this::fake);

    private static AiConnection connection(String name, String model) {
        return new AiConnection(null, name, AiProviderKind.OPENAI_COMPATIBLE, "https://" + name + ".example", null,
                "k", model);
    }

    /** A gateway that answers with its model name, or fails when the provider is called "Down". */
    private LlmGateway fake(AiConnection connection) {
        return new LlmGateway() {
            @Override
            public String completeJson(LlmRole role, String systemPrompt, String userPrompt) {
                calls.add(connection.providerName() + "/" + connection.model());
                if (connection.providerName().equals("Down")) {
                    throw new LlmProviderException(LlmFailureType.UNAVAILABLE);
                }
                return connection.model();
            }

            @Override
            public byte[] generateImage(String prompt) {
                calls.add(connection.providerName() + "/" + connection.model());
                return new byte[]{1};
            }
        };
    }

    @AfterEach
    void clean() {
        AnsweredModels.clear();
    }

    @Test
    void eachRoleUsesItsOwnBindingAndRecordsTheModelThatAnswered() {
        bindings.put(AiFeature.GENERATION_GENERATOR, new AiBinding(AiFeature.GENERATION_GENERATOR,
                connection("CLIProxyAPI", "gpt-6-luna"), null, 1));
        bindings.put(AiFeature.GENERATION_REVIEWER, new AiBinding(AiFeature.GENERATION_REVIEWER,
                connection("CLIProxyAPI", "reviewer-x"), null, 1));

        assertThat(gateway.completeJson(LlmRole.GENERATOR, "s", "u")).isEqualTo("gpt-6-luna");
        assertThat(gateway.completeJson(LlmRole.REVIEWER, "s", "u")).isEqualTo("reviewer-x");
        assertThat(AnsweredModels.of(AiFeature.GENERATION_REVIEWER, "?")).isEqualTo("reviewer-x");
    }

    @Test
    void aFailingProviderIsReplacedByTheSharedBackupAndTheBackupModelIsRecorded() {
        bindings.put(AiFeature.GENERATION_GENERATOR, new AiBinding(AiFeature.GENERATION_GENERATOR,
                connection("Down", "gpt-6-luna"), connection("Capstone", "Capstone"), 1));

        assertThat(gateway.completeJson(LlmRole.GENERATOR, "s", "u")).isEqualTo("Capstone");
        assertThat(calls).containsExactly("Down/gpt-6-luna", "Capstone/Capstone");
        assertThat(AnsweredModels.of(AiFeature.GENERATION_GENERATOR, "?")).isEqualTo("Capstone");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FALLBACK_USED);
    }

    @Test
    void withoutABackupTheFailureStopsTheCall() {
        bindings.put(AiFeature.GENERATION_GENERATOR, new AiBinding(AiFeature.GENERATION_GENERATOR,
                connection("Down", "m"), null, 1));

        assertThatThrownBy(() -> gateway.completeJson(LlmRole.GENERATOR, "s", "u"))
                .isInstanceOf(LlmProviderException.class);
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FAILED);
    }

    @Test
    void picturesUseThePictureBinding() {
        bindings.put(AiFeature.GENERATION_PICTURE, new AiBinding(AiFeature.GENERATION_PICTURE,
                connection("CLIProxyAPI", "gpt-image-2"), null, 1));

        gateway.generateImage("a chart");

        assertThat(calls).containsExactly("CLIProxyAPI/gpt-image-2");
        assertThat(AnsweredModels.of(AiFeature.GENERATION_PICTURE, "?")).isEqualTo("gpt-image-2");
    }
}
