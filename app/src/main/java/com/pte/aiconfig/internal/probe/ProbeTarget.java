package com.pte.aiconfig.internal.probe;

import com.pte.shared.ai.AiProviderKind;

/** What one connection test calls; the key is never printed. */
public record ProbeTarget(AiProviderKind kind, String baseUrl, String region, String apiKey, String model) {

    @Override
    public String toString() {
        return "ProbeTarget[kind=" + kind + ", baseUrl=" + baseUrl + ", region=" + region + ", model=" + model + "]";
    }
}
