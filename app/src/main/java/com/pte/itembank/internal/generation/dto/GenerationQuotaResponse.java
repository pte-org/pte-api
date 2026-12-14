package com.pte.itembank.internal.generation.dto;

/**
 * The caller's use of today's allowance (UTC day), so the form can warn before submitting. {@code remaining} and
 * {@code scope} come from the tighter non-zero daily limit and are null when both daily limits are unlimited;
 * {@code dailyLimit} is the caller's own limit (0 = unlimited). {@code maxItemsPerBatch} is the batch cap in force.
 * {@code pictureEnabled} says whether a Describe Image question may ask for an AI-painted picture.
 * {@code generationEnabled} is false while generation is off (deployment flag or the admin's AI switch), so the
 * entry points can be locked before a person fills in a form that would be refused.
 * {@code usedTodayGlobal} is what everyone together asked for today, read against the system-wide daily limit.
 */
public record GenerationQuotaResponse(long usedToday, int dailyLimit, Integer remaining, boolean unlimited,
                                      QuotaScope scope, int maxItemsPerBatch, boolean pictureEnabled,
                                      boolean generationEnabled, long usedTodayGlobal,
                                      /* Provider calls one question may make, and the writing rounds they allow. */
                                      int maxCallsPerItem, int maxRounds) {
}
