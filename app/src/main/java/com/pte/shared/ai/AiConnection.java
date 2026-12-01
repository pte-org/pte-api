package com.pte.shared.ai;

import java.util.Objects;
import java.util.UUID;

/**
 * Where one AI call goes: the provider and the model. {@code providerId} is null for a connection read from the
 * environment before any provider was saved. The key is masked in {@link #toString()}.
 */
public record AiConnection(UUID providerId, String providerName, AiProviderKind kind, String baseUrl, String region,
                           String apiKey, String model) {

    private static final String MASK = "****";

    /** The same provider and model: retrying one after the other would hit the very target that just failed. */
    public boolean sameTargetAs(AiConnection other) {
        return other != null && Objects.equals(providerName, other.providerName) && Objects.equals(model, other.model);
    }

    public AiConnection withModel(String newModel) {
        return new AiConnection(providerId, providerName, kind, baseUrl, region, apiKey, newModel);
    }

    @Override
    public String toString() {
        return "AiConnection[provider=" + providerName + ", kind=" + kind + ", baseUrl=" + baseUrl + ", region="
                + region + ", apiKey=" + (apiKey == null || apiKey.isEmpty() ? "" : MASK) + ", model=" + model + "]";
    }
}
