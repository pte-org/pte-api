package com.pte.aiconfig.internal.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * The main provider and model of one feature, and its backup. The picture feature's main entry takes a model only; a
 * null {@code backupProviderId} removes the backup.
 */
public record FeatureBindingRequest(
        UUID providerId,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String model,
        UUID backupProviderId,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String backupModel) {
}
