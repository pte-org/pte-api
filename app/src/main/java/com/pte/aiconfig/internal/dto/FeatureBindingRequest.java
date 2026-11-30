package com.pte.aiconfig.internal.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** The provider and model of one feature; the picture slot takes a model only. */
public record FeatureBindingRequest(
        UUID providerId,
        @Pattern(regexp = "[A-Za-z0-9._:/@+-]+") @Size(max = 100) String model) {
}
