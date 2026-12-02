package com.pte.billing.internal.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TenantApplicationResponse(
        UUID publicId,
        String orgName,
        String orgType,
        String requestedCode,
        String contactEmail,
        String contactPhone,
        String taxCode,
        String status,
        UUID reviewedBy,
        Instant reviewedAt,
        String rejectReason,
        Instant submittedAt,
        /** When the review SLA runs out; only set while the application is still waiting for review. */
        Instant responseDueAt,
        /** Street address the applicant gave; null for applications that predate the address fields. */
        String address,
        String provinceName,
        String wardName,
        /** Screening answers with the questions as asked; empty when the application has none. */
        List<ApplicationAnswerResponse> answers) {
}
