package com.pte.aiconfig.internal.dto;

import com.pte.shared.ai.AiProviderKind;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A connection test of unsaved values, or of a saved provider ({@code providerId}) with any field overridden. With
 * {@code picture} true the model is asked to draw, and with {@code audio} true to write down a short recording,
 * instead of answering a short chat (OpenAI-compatible only).
 */
public record ProviderTestRequest(
        UUID providerId,
        AiProviderKind kind,
        @Size(max = 300) String baseUrl,
        @Pattern(regexp = "[a-z0-9]+") @Size(max = 40) String region,
        @Size(max = 500) String apiKey,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String model,
        Boolean picture,
        Boolean audio) {

    @Override
    public String toString() {
        return "ProviderTestRequest[providerId=" + providerId + ", kind=" + kind + ", baseUrl=" + baseUrl + "]";
    }
}
