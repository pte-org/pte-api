package com.pte.aiconfig.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** The shared backup: one OpenAI-compatible provider with a text model and a picture model. */
public record BackupRequest(
        @NotNull UUID providerId,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String textModel,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String pictureModel) {
}
