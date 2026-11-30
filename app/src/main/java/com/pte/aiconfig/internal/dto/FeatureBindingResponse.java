package com.pte.aiconfig.internal.dto;

import com.pte.shared.ai.AiFeature;

import java.time.Instant;
import java.util.UUID;

/**
 * One feature: its provider and model, whether the shared backup covers it ({@code backupState} = ACTIVE,
 * SAME_AS_MAIN or NONE) and how its last call on this instance went.
 */
public record FeatureBindingResponse(AiFeature feature, UUID providerId, String providerName, String model,
                                     String backupState, String backupProviderName, String backupModel,
                                     String lastOutcome, String lastCode, Instant lastAt) {
}
