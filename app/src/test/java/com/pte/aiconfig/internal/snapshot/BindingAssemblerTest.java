package com.pte.aiconfig.internal.snapshot;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BindingAssemblerTest {

    private static Map<String, ProviderSpec> providers() {
        Map<String, ProviderSpec> providers = new LinkedHashMap<>();
        providers.put("Capstone", new ProviderSpec(null, "Capstone", AiProviderKind.OPENAI_COMPATIBLE,
                "https://gateway.example/v1", null, "gw-key"));
        providers.put("CLIProxyAPI", new ProviderSpec(null, "CLIProxyAPI", AiProviderKind.OPENAI_COMPATIBLE,
                "https://proxy.example/v1", null, "px-key"));
        providers.put("Kokoro", new ProviderSpec(null, "Kokoro", AiProviderKind.KOKORO, "https://tts.example", null, ""));
        providers.put("Azure", new ProviderSpec(null, "Azure", AiProviderKind.AZURE_SPEECH, null, "southeastasia", "az"));
        return providers;
    }

    private static Map<AiFeature, SlotSpec> slots() {
        Map<AiFeature, SlotSpec> slots = new EnumMap<>(AiFeature.class);
        slots.put(AiFeature.GENERATION_GENERATOR,
                new SlotSpec("CLIProxyAPI", "gpt-6-luna").withBackup("Capstone", "Capstone"));
        slots.put(AiFeature.GENERATION_PICTURE, new SlotSpec(null, "gpt-image-2").withBackup("Capstone", "cx/gpt-6-luna"));
        slots.put(AiFeature.CHAT, new SlotSpec("Capstone", "Capstone").withBackup("Capstone", "Capstone"));
        slots.put(AiFeature.SPEECH_SYNTHESIS, new SlotSpec("Kokoro", null));
        slots.put(AiFeature.SCORING_AUDIO, new SlotSpec("Azure", null));
        return slots;
    }

    @Test
    void eachFeatureFallsBackToItsOwnBackupAndThePictureDrawsWithTheGeneratorsProvider() {
        Map<AiFeature, AiBinding> bindings = BindingAssembler.assemble(providers(), slots(), 3);

        AiBinding generator = bindings.get(AiFeature.GENERATION_GENERATOR);
        assertThat(generator.primary().providerName()).isEqualTo("CLIProxyAPI");
        assertThat(generator.backup().providerName()).isEqualTo("Capstone");
        assertThat(generator.revision()).isEqualTo(3);
        AiBinding picture = bindings.get(AiFeature.GENERATION_PICTURE);
        assertThat(picture.primary().providerName()).isEqualTo("CLIProxyAPI");
        assertThat(picture.primary().model()).isEqualTo("gpt-image-2");
        assertThat(picture.backup().providerName()).isEqualTo("Capstone");
        assertThat(picture.backup().model()).isEqualTo("cx/gpt-6-luna");
    }

    @Test
    void aBackupThatIsTheSameTargetAsTheMainOneIsLeftOut() {
        AiBinding chat = BindingAssembler.assemble(providers(), slots(), 1).get(AiFeature.CHAT);

        assertThat(chat.primary().model()).isEqualTo("Capstone");
        assertThat(chat.hasBackup()).isFalse();
    }

    @Test
    void speechServicesHaveNoModelAndBackUpOnlyWithTheirOwnKind() {
        Map<AiFeature, AiBinding> bindings = BindingAssembler.assemble(providers(), slots(), 1);

        assertThat(bindings.get(AiFeature.SPEECH_SYNTHESIS).hasBackup()).isFalse();
        assertThat(bindings.get(AiFeature.SPEECH_SYNTHESIS).primary().model()).isNull();
        assertThat(bindings.get(AiFeature.SCORING_AUDIO).primary().region()).isEqualTo("southeastasia");

        Map<String, ProviderSpec> providers = providers();
        providers.put("Kokoro 2", new ProviderSpec(null, "Kokoro 2", AiProviderKind.KOKORO, "https://tts2.example", null, ""));
        Map<AiFeature, SlotSpec> slots = slots();
        slots.put(AiFeature.SPEECH_SYNTHESIS, new SlotSpec("Kokoro", null).withBackup("Kokoro 2", null));
        slots.put(AiFeature.SCORING_AUDIO, new SlotSpec("Azure", null).withBackup("Capstone", "m"));
        Map<AiFeature, AiBinding> withBackups = BindingAssembler.assemble(providers, slots, 1);
        assertThat(withBackups.get(AiFeature.SPEECH_SYNTHESIS).backup().baseUrl()).isEqualTo("https://tts2.example");
        assertThat(withBackups.get(AiFeature.SCORING_AUDIO).hasBackup()).isFalse();
    }

    @Test
    void practiceSpeakingTakesAzureOnly() {
        Map<AiFeature, SlotSpec> slots = slots();
        slots.put(AiFeature.PRACTICE_SCORING_AUDIO, new SlotSpec("Azure", null));
        assertThat(BindingAssembler.assemble(providers(), slots, 1).get(AiFeature.PRACTICE_SCORING_AUDIO).primary()
                .kind()).isEqualTo(AiProviderKind.AZURE_SPEECH);

        slots.put(AiFeature.PRACTICE_SCORING_AUDIO, new SlotSpec("Capstone", "audio-model"));
        assertThat(BindingAssembler.assemble(providers(), slots, 1)).doesNotContainKey(AiFeature.PRACTICE_SCORING_AUDIO);
    }

    @Test
    void anUnboundFeatureAWrongKindOrAMissingModelIsNotBound() {
        Map<AiFeature, SlotSpec> slots = slots();
        slots.put(AiFeature.SCORING_TEXT, new SlotSpec("Azure", "x"));
        slots.put(AiFeature.GENERATION_REVIEWER, new SlotSpec("Capstone", " "));

        Map<AiFeature, AiBinding> bindings = BindingAssembler.assemble(providers(), slots, 1);

        assertThat(bindings).doesNotContainKeys(AiFeature.SCORING_TEXT, AiFeature.GENERATION_REVIEWER);
    }

    @Test
    void theKeyIsMaskedWhenAConnectionIsPrinted() {
        AiBinding chat = BindingAssembler.assemble(providers(), slots(), 1).get(AiFeature.CHAT);

        assertThat(chat.toString()).doesNotContain("gw-key").contains("****");
    }
}
