package com.pte.scoring.dto.response;

import java.util.List;

public record ExaminerSessionQueueResponse(
        List<ExaminerSessionQueueItemResponse> items,
        int page,
        int size,
        long totalItems,
        int totalPages) {
}
