package com.pte.practice.internal.service.response;

import com.pte.billing.BillingSettingsService;
import com.pte.practice.internal.config.PracticeScoringProperties;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.enums.PracticeScoringStatus;
import com.pte.scoring.PracticeScoringFailure;

/**
 * The two admin-tunable limits on practice AI scoring: how many requests a student may send per minute and how many
 * times a failed answer may be retried. Both are platform settings read on every call, with the deployment values as
 * fallback, so an admin change applies without a restart.
 */
public class PracticeScoringLimits {

    private final BillingSettingsService billingSettings;
    private final PracticeScoringProperties properties;
    private final String timedOutFailureCode;

    public PracticeScoringLimits(BillingSettingsService billingSettings, PracticeScoringProperties properties,
            String timedOutFailureCode) {
        this.billingSettings = billingSettings;
        this.properties = properties;
        this.timedOutFailureCode = timedOutFailureCode;
    }

    public int requestsPerMinute() {
        return billingSettings.practiceScoringRateLimitPerMinute(properties.getRateLimitPerMinute());
    }

    /** A failed answer can be retried while it has retries left and its failure is one a retry can fix. */
    public boolean isRetryable(PracticeResponse item) {
        if (item.getScoringStatus() != PracticeScoringStatus.FAILED) {
            return false;
        }
        int maxRetries = billingSettings.practiceScoringMaxRetries(properties.getMaxRetries());
        if (item.getScoringAttempts() >= 1 + maxRetries) {
            return false;
        }
        String code = item.getScoringFailureCode();
        if (timedOutFailureCode.equals(code)) {
            return true;
        }
        try {
            return code != null && PracticeScoringFailure.valueOf(code).isRetryable();
        } catch (IllegalArgumentException unknownCode) {
            return false;
        }
    }
}
