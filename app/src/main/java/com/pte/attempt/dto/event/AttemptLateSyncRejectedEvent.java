package com.pte.attempt.dto.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Fired when an attempt to save an answer is rejected because it arrived after the deadline.
 * Used to record an incident for proctor/host handling.
 */
public record AttemptLateSyncRejectedEvent(
        UUID attemptPublicId,
        UUID sessionPublicId,
        UUID tenantId,
        UUID studentPublicId,
        Instant rejectedAt) {
}
