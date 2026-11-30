package com.pte.aiconfig.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The admin's own password, asked again before a stored key is shown. */
public record KeyRevealRequest(@NotBlank @Size(max = 200) String currentPassword) {

    @Override
    public String toString() {
        return "KeyRevealRequest[currentPassword=****]";
    }
}
