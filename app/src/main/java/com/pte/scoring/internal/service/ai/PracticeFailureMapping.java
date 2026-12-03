package com.pte.scoring.internal.service.ai;

import com.pte.scoring.PracticeScoringFailure;
import com.pte.scoring.domain.enums.AiFailureReason;

/** The public reason a practice answer could not be scored, from the provider failure behind it. */
final class PracticeFailureMapping {

    private PracticeFailureMapping() {
    }

    static PracticeScoringFailure failureOf(AiFailureReason reason) {
        return switch (reason) {
            case PROVIDER_RATE_LIMITED, PROVIDER_UNAVAILABLE, PROVIDER_NETWORK_ERROR ->
                    PracticeScoringFailure.PROVIDER_UNAVAILABLE;
            case PROVIDER_TIMEOUT -> PracticeScoringFailure.BUDGET_EXCEEDED;
            case PROVIDER_RESPONSE_INVALID -> PracticeScoringFailure.PROVIDER_RESPONSE_INVALID;
            case PROVIDER_AUTH_FAILED, PROVIDER_BAD_REQUEST, PROVIDER_CONTENT_BLOCKED ->
                    PracticeScoringFailure.PROVIDER_REJECTED;
            case AUDIO_UNSUPPORTED, AUDIO_TOO_LONG -> PracticeScoringFailure.INVALID_PAYLOAD;
            case AI_DISABLED -> PracticeScoringFailure.AI_DISABLED;
            case INTERNAL_ERROR -> PracticeScoringFailure.INTERNAL;
        };
    }
}
