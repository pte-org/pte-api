package com.pte.aiconfig.internal.dto;

import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;

import java.time.Instant;
import java.util.UUID;

/**
 * One feature: its main provider, model and kind; the backup the admin set ({@code backupState} = ACTIVE, SAME_AS_MAIN
 * when it equals the main one and is not used, or NONE); and how its last call on this instance went.
 */
public record FeatureBindingResponse(AiFeature feature, UUID providerId, String providerName, String model,
                                     AiProviderKind providerKind, String backupState, UUID backupProviderId,
                                     String backupProviderName, String backupModel, String lastOutcome,
                                     String lastCode, Instant lastAt) {
}
