package com.pte.itembank.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * What a bulk step did: how many questions moved, the ones left where they were with the reason the single step gave,
 * and how many more wait beyond the cap of one bulk step.
 */
public record BulkQuestionResult(int done, List<Skipped> skipped, long remaining) {

    /** A question that did not move, and why (the code or message the single step refused it with). */
    public record Skipped(UUID publicId, String reason) {
    }
}
