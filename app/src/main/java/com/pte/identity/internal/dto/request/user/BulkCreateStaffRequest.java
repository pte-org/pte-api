package com.pte.identity.internal.dto.request.user;

import java.util.List;
import java.util.UUID;

public record BulkCreateStaffRequest(
        List<BulkCreateStaffRow> rows,
        UUID tenantId,
        Boolean sendCredentialsEmail) {
}
