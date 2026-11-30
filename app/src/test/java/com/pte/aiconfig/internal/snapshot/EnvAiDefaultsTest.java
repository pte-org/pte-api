package com.pte.aiconfig.internal.snapshot;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiFeature;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EnvAiDefaultsTest {

    private static MockEnvironment gatewayOnly() {
        return new MockEnvironment()
                .withProperty("itembank.generation.llm.base-url", "https://gateway.example/v1")
                .withProperty("itembank.generation.llm.api-key", "gw-key")
                .withProperty("itembank.generation.llm.generator-model", "Capstone")
                .withProperty("itembank.generation.llm.reviewer-model", "Capstone")
                .withProperty("chat.ai.model", "Capstone")
                .withProperty("scoring.ai.gateway.base-url", "https://gateway.example/v1")
                .withProperty("scoring.ai.gateway.api-key", "gw-key")
                .withProperty("scoring.ai.gateway.model", "Capstone");
    }

    private static Map<AiFeature, AiBinding> bindings(MockEnvironment env) {
        EnvAiDefaults defaults = new EnvAiDefaults(env);
        return BindingAssembler.assemble(defaults.providers(), defaults.slots(), 0);
    }

    @Test
    void withoutAPrimaryProviderEverythingRunsOnTheGatewayAndTheBackupIsLeftOut() {
        Map<AiFeature, AiBinding> bindings = bindings(gatewayOnly());

        assertThat(bindings.get(AiFeature.GENERATION_GENERATOR).primary().providerName()).isEqualTo("Capstone");
        assertThat(bindings.get(AiFeature.GENERATION_GENERATOR).hasBackup()).isFalse();
        assertThat(bindings.get(AiFeature.CHAT).primary().providerName()).isEqualTo("Capstone");
        assertThat(bindings.get(AiFeature.SCORING_TEXT).primary().providerName()).isEqualTo("Capstone");
        assertThat(bindings).doesNotContainKeys(AiFeature.GENERATION_PICTURE, AiFeature.SCORING_AUDIO,
                AiFeature.SPEECH_SYNTHESIS);
    }

    @Test
    void aPrimaryProviderAnswersGenerationWithTheGatewayAsItsBackup() {
        MockEnvironment env = gatewayOnly()
                .withProperty("itembank.generation.primary.base-url", "https://proxy.example/v1")
                .withProperty("itembank.generation.primary.api-key", "px-key")
                .withProperty("itembank.generation.primary.generator-model", "gpt-6-luna")
                .withProperty("itembank.generation.primary.image-model", "gpt-image-2");

        Map<AiFeature, AiBinding> bindings = bindings(env);

        AiBinding generator = bindings.get(AiFeature.GENERATION_GENERATOR);
        assertThat(generator.primary().providerName()).isEqualTo("CLIProxyAPI");
        assertThat(generator.primary().model()).isEqualTo("gpt-6-luna");
        assertThat(generator.backup().providerName()).isEqualTo("Capstone");
        assertThat(bindings.get(AiFeature.GENERATION_REVIEWER).primary().model()).isEqualTo("gpt-6-luna");
        assertThat(bindings.get(AiFeature.GENERATION_PICTURE).primary().model()).isEqualTo("gpt-image-2");
        assertThat(bindings.get(AiFeature.GENERATION_PICTURE).hasBackup()).isFalse();
    }

    @Test
    void aGatewayPictureModelIsUsedOnlyWhenTheEnvironmentNamesOne() {
        MockEnvironment env = gatewayOnly().withProperty("itembank.generation.llm.image-model", "gw-image-1");

        Map<AiFeature, AiBinding> bindings = bindings(env);

        assertThat(bindings.get(AiFeature.GENERATION_PICTURE).primary().model()).isEqualTo("gw-image-1");
    }

    @Test
    void azureAndKokoroAreImportedWhenConfigured() {
        MockEnvironment env = gatewayOnly()
                .withProperty("scoring.ai.azure.speech-key", "az-key")
                .withProperty("scoring.ai.azure.speech-region", "southeastasia")
                .withProperty("itembank.generation.kokoro.base-url", "http://kokoro:8880");

        Map<AiFeature, AiBinding> bindings = bindings(env);

        assertThat(bindings.get(AiFeature.SCORING_AUDIO).primary().region()).isEqualTo("southeastasia");
        assertThat(bindings.get(AiFeature.SPEECH_SYNTHESIS).primary().baseUrl()).isEqualTo("http://kokoro:8880");
    }

    @Test
    void aScoringGatewayOfItsOwnBecomesASeparateProvider() {
        MockEnvironment env = gatewayOnly()
                .withProperty("scoring.ai.gateway.base-url", "https://scoring.example/v1")
                .withProperty("scoring.ai.gateway.api-key", "sc-key");

        AiBinding scoring = bindings(env).get(AiFeature.SCORING_TEXT);

        assertThat(scoring.primary().providerName()).isEqualTo("Scoring gateway");
        assertThat(scoring.backup().providerName()).isEqualTo("Capstone");
    }
}
