package com.pte.identity.internal.dto.request.profile;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Binds a finished student-photo upload (see {@code POST /api/v1/objects}) to a student. */
public record SetStudentPhotoRequest(@NotNull UUID mediaPublicId) {
}
