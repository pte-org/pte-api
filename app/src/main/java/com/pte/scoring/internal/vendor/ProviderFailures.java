package com.pte.scoring.internal.vendor;

import com.pte.scoring.domain.enums.AiFailureReason;

/** Which provider failures are worth trying the backup for. */
public final class ProviderFailures {

    private ProviderFailures() {
    }

    /**
     * The provider's own trouble (outage, timeout, rate limit, refused key) is worth the backup; a blocked or malformed
     * answer would fail there too, and a switched-off capability must not be worked around.
     */
    public static boolean backupWorthy(AiFailureReason reason) {
        return reason != null && (reason.isTransient() || reason == AiFailureReason.PROVIDER_AUTH_FAILED)
                && reason != AiFailureReason.AI_DISABLED;
    }

    public static String reasonName(AiProviderException failure) {
        return failure.getReason() == null ? AiFailureReason.INTERNAL_ERROR.name() : failure.getReason().name();
    }
}
