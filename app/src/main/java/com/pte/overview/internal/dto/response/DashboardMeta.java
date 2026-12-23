package com.pte.overview.internal.dto.response;

import java.time.Instant;

/**
 * Response metadata. The window is the {@code [windowStart, windowEnd)} interval of
 * {@code windowDays} days; {@code customRange} is true when it came from an explicit
 * {@code from..to} rather than a rolling preset. Every trend compares it with
 * {@code [previousStart, previousEnd)}: {@code compare} is {@code PREVIOUS_PERIOD} (the equally
 * long stretch right before) or {@code SAME_PERIOD_LAST_YEAR}. {@code zone} is the time zone used
 * for calendar (day and month) buckets.
 */
public record DashboardMeta(Instant generatedAt, int windowDays, Instant windowStart, Instant windowEnd,
        String zone, boolean customRange, String compare, Instant previousStart, Instant previousEnd) {
}
