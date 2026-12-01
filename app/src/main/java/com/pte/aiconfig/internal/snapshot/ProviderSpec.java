package com.pte.aiconfig.internal.snapshot;

import com.pte.shared.ai.AiProviderKind;

import java.util.UUID;

/** A provider with its key in clear, as read from the environment or decrypted from the database. */
public record ProviderSpec(UUID id, String name, AiProviderKind kind, String baseUrl, String region, String apiKey) {

    @Override
    public String toString() {
        return "ProviderSpec[name=" + name + ", kind=" + kind + ", baseUrl=" + baseUrl + ", region=" + region + "]";
    }
}
