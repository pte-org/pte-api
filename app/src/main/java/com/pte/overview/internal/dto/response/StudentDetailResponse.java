package com.pte.overview.internal.dto.response;

import com.pte.enrollment.StudentAssignmentView;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Account and current assignment context for the tenant student workspace. */
public record StudentDetailResponse(
        UUID publicId,
        String username,
        String email,
        String fullName,
        UUID tenantId,
        String status,
        List<String> roles,
        String studentCode,
        String phone,
        LocalDate dateOfBirth,
        boolean mustChangePassword,
        StudentAssignmentView assignment,
        boolean hasPhoto,
        String photoThumbnailUrl,
        String photoUrl) {
}
