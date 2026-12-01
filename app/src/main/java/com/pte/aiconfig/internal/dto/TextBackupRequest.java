package com.pte.aiconfig.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** One OpenAI-compatible provider and model to set as the backup of every bound text feature at once. */
public record TextBackupRequest(
        @NotNull UUID providerId,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String model) {
}
