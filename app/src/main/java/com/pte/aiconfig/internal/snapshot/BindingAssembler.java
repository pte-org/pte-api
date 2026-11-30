package com.pte.aiconfig.internal.snapshot;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;

import java.util.EnumMap;
import java.util.Map;

/**
 * Turns providers and slots into the binding of every feature: the main connection, plus the shared backup unless
 * the feature has none (Azure, Kokoro) or the backup would hit the same provider and model as the main one.
 */
public final class BindingAssembler {

    private BindingAssembler() {
    }

    public static Map<AiFeature, AiBinding> assemble(Map<String, ProviderSpec> providers, Map<AiFeature, SlotSpec> slots,
                                                    long revision) {
        Map<AiFeature, AiBinding> bindings = new EnumMap<>(AiFeature.class);
        for (AiFeature feature : AiFeature.values()) {
            AiConnection primary = connection(feature, providers, slots);
            if (primary == null) {
                continue;
            }
            AiFeature backupSlot = feature.backupSlot();
            AiConnection backup = backupSlot == null ? null : connection(backupSlot, providers, slots);
            if (backup != null && backup.sameTargetAs(primary)) {
                backup = null;
            }
            bindings.put(feature, new AiBinding(feature, primary, backup, revision));
        }
        return bindings;
    }

    /** Null when the slot is unbound, its provider is gone or of the wrong kind, or a model-based slot has no model. */
    static AiConnection connection(AiFeature feature, Map<String, ProviderSpec> providers,
                                   Map<AiFeature, SlotSpec> slots) {
        SlotSpec slot = slots.get(feature);
        if (slot == null) {
            return null;
        }
        String providerName = feature == AiFeature.GENERATION_PICTURE ? generatorProvider(slots) : slot.providerName();
        ProviderSpec provider = providerName == null ? null : providers.get(providerName);
        if (provider == null || provider.kind() != feature.requiredKind()) {
            return null;
        }
        boolean needsModel = provider.kind() == AiProviderKind.OPENAI_COMPATIBLE;
        if (needsModel && (slot.model() == null || slot.model().isBlank())) {
            return null;
        }
        return new AiConnection(provider.id(), provider.name(), provider.kind(), provider.baseUrl(), provider.region(),
                provider.apiKey(), needsModel ? slot.model().strip() : null);
    }

    private static String generatorProvider(Map<AiFeature, SlotSpec> slots) {
        SlotSpec generator = slots.get(AiFeature.GENERATION_GENERATOR);
        return generator == null ? null : generator.providerName();
    }
}
