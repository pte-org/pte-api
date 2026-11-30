package com.pte.aiconfig.internal.dto;

import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;

import java.util.List;
import java.util.UUID;

/** A provider as the admin sees it: never the key, only whether one is set and its last characters. */
public record ProviderResponse(UUID id, String name, AiProviderKind kind, String baseUrl, String region,
                               boolean keySet, String keyLast4, List<AiFeature> usedBy) {
}
