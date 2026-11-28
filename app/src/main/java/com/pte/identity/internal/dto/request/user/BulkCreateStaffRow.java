package com.pte.identity.internal.dto.request.user;

import java.time.LocalDate;

public record BulkCreateStaffRow(
        String email,
        String fullName,
        String role,
        String phone,
        LocalDate dateOfBirth) {
}
