package com.pte.aiconfig.internal.snapshot;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the environment configured before the admin page existed, as providers and slots. It seeds the database on
 * the first start, and serves the AI features while no master key is set.
 */
@Component
public class EnvAiDefaults {

    private final Environment env;

    public EnvAiDefaults(Environment env) {
        this.env = env;
    }

    public Map<String, ProviderSpec> providers() {
        Map<String, ProviderSpec> providers = new LinkedHashMap<>();
        addUrlProvider(providers, AiConfigConstants.SEED_GATEWAY_NAME, AiProviderKind.OPENAI_COMPATIBLE,
                AiConfigConstants.ENV_GATEWAY_URL, AiConfigConstants.ENV_GATEWAY_KEY);
        addUrlProvider(providers, AiConfigConstants.SEED_PRIMARY_NAME, AiProviderKind.OPENAI_COMPATIBLE,
                AiConfigConstants.ENV_PRIMARY_URL, AiConfigConstants.ENV_PRIMARY_KEY);
        if (!scoringUsesGateway()) {
            addUrlProvider(providers, AiConfigConstants.SEED_SCORING_GATEWAY_NAME, AiProviderKind.OPENAI_COMPATIBLE,
                    AiConfigConstants.ENV_SCORING_URL, AiConfigConstants.ENV_SCORING_KEY);
        }
        addUrlProvider(providers, AiConfigConstants.SEED_KOKORO_NAME, AiProviderKind.KOKORO,
                AiConfigConstants.ENV_KOKORO_URL, AiConfigConstants.ENV_KOKORO_KEY);
        String azureKey = text(AiConfigConstants.ENV_AZURE_KEY);
        String region = text(AiConfigConstants.ENV_AZURE_REGION);
        if (!azureKey.isEmpty() && !region.isEmpty()) {
            providers.put(AiConfigConstants.SEED_AZURE_NAME, new ProviderSpec(null, AiConfigConstants.SEED_AZURE_NAME,
                    AiProviderKind.AZURE_SPEECH, null, region, azureKey));
        }
        return providers;
    }

    public Map<AiFeature, SlotSpec> slots() {
        Map<AiFeature, SlotSpec> slots = new EnumMap<>(AiFeature.class);
        String gateway = AiConfigConstants.SEED_GATEWAY_NAME;
        String gatewayModel = text(AiConfigConstants.ENV_GATEWAY_GENERATOR_MODEL, AiConfigConstants.DEFAULT_GATEWAY_MODEL);
        // No default: a picture model the gateway cannot serve would only fail. Unset = pictures drawn as charts.
        String gatewayPicture = text(AiConfigConstants.ENV_GATEWAY_PICTURE_MODEL);
        if (text(AiConfigConstants.ENV_PRIMARY_URL).isEmpty()) {
            slots.put(AiFeature.GENERATION_GENERATOR, new SlotSpec(gateway, gatewayModel));
            slots.put(AiFeature.GENERATION_REVIEWER, new SlotSpec(gateway,
                    text(AiConfigConstants.ENV_GATEWAY_REVIEWER_MODEL, gatewayModel)));
            putPicture(slots, AiFeature.GENERATION_PICTURE, null, gatewayPicture);
        } else {
            String primary = AiConfigConstants.SEED_PRIMARY_NAME;
            String primaryModel = text(AiConfigConstants.ENV_PRIMARY_GENERATOR_MODEL);
            slots.put(AiFeature.GENERATION_GENERATOR, new SlotSpec(primary, primaryModel));
            slots.put(AiFeature.GENERATION_REVIEWER, new SlotSpec(primary,
                    text(AiConfigConstants.ENV_PRIMARY_REVIEWER_MODEL, primaryModel)));
            putPicture(slots, AiFeature.GENERATION_PICTURE, null, text(AiConfigConstants.ENV_PRIMARY_PICTURE_MODEL));
        }
        slots.put(AiFeature.SPEECH_SYNTHESIS, new SlotSpec(AiConfigConstants.SEED_KOKORO_NAME, null));
        slots.put(AiFeature.CHAT, new SlotSpec(gateway, text(AiConfigConstants.ENV_CHAT_MODEL, gatewayModel)));
        String scoringProvider = scoringUsesGateway() ? gateway : AiConfigConstants.SEED_SCORING_GATEWAY_NAME;
        slots.put(AiFeature.SCORING_TEXT,
                new SlotSpec(scoringProvider, text(AiConfigConstants.ENV_SCORING_MODEL, gatewayModel)));
        slots.put(AiFeature.SCORING_AUDIO, new SlotSpec(AiConfigConstants.SEED_AZURE_NAME, null));
        if (AiConfigConstants.PRACTICE_SPEECH_AZURE.equalsIgnoreCase(text(AiConfigConstants.ENV_PRACTICE_SPEECH_VENDOR))) {
            slots.put(AiFeature.PRACTICE_SCORING_AUDIO, new SlotSpec(AiConfigConstants.SEED_AZURE_NAME, null));
        }
        // The gateway backs up every text feature, and the picture when the gateway names a picture model; a backup
        // equal to the main provider and model is dropped when the bindings are built.
        slots.replaceAll((feature, slot) -> feature.isText() ? slot.withBackup(gateway, gatewayModel) : slot);
        if (!gatewayPicture.isBlank()) {
            slots.computeIfPresent(AiFeature.GENERATION_PICTURE, (feature, slot) -> slot.withBackup(gateway, gatewayPicture));
        }
        return slots;
    }

    /** A picture slot only when its model is set, so an empty one is not stored as a model that cannot answer. */
    private static void putPicture(Map<AiFeature, SlotSpec> slots, AiFeature feature, String provider, String model) {
        if (!model.isBlank()) {
            slots.put(feature, new SlotSpec(provider, model));
        }
    }

    /** Scoring has its own gateway variables; left empty, they point at the AI gateway. */
    private boolean scoringUsesGateway() {
        String scoringUrl = text(AiConfigConstants.ENV_SCORING_URL);
        if (scoringUrl.isEmpty()) {
            return true;
        }
        return scoringUrl.equals(text(AiConfigConstants.ENV_GATEWAY_URL))
                && text(AiConfigConstants.ENV_SCORING_KEY).equals(text(AiConfigConstants.ENV_GATEWAY_KEY));
    }

    private void addUrlProvider(Map<String, ProviderSpec> providers, String name, AiProviderKind kind,
                                String urlProperty, String keyProperty) {
        String url = text(urlProperty);
        if (!url.isEmpty()) {
            providers.put(name, new ProviderSpec(null, name, kind, url, null, text(keyProperty)));
        }
    }

    private String text(String property) {
        return text(property, "");
    }

    private String text(String property, String fallback) {
        String value = env.getProperty(property);
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}
