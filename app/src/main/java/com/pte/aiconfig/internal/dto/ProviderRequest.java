package com.pte.aiconfig.internal.dto;

import com.pte.shared.ai.AiProviderKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A provider to create or edit. On an edit a null field keeps its value; a null key keeps the stored key. Changing
 * the address, region or key needs {@code currentPassword} and passes a live test first ({@code testModel} for an
 * OpenAI-compatible provider).
 */
public record ProviderRequest(
        @NotBlank @Size(max = 80) String name,
        @NotNull AiProviderKind kind,
        @Size(max = 300) String baseUrl,
        @Pattern(regexp = "[a-z0-9]+") @Size(max = 40) String region,
        @Size(max = 500) String apiKey,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String testModel,
        @Size(max = 200) String currentPassword) {

    @Override
    public String toString() {
        return "ProviderRequest[name=" + name + ", kind=" + kind + ", baseUrl=" + baseUrl + ", region=" + region + "]";
    }
}
