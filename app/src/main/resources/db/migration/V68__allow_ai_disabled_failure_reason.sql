-- AiFailureReason.AI_DISABLED (the platform setting turned exam scoring off) was never allowed by this check, so the
-- worker could not record it and the answer stayed AI_SCORING. It is a retryable failure like the provider ones.
ALTER TABLE answer_evaluations
    DROP CONSTRAINT answer_evaluations_failure_reason_check,
    ADD CONSTRAINT answer_evaluations_failure_reason_check CHECK (failure_reason IN (
        'PROVIDER_RATE_LIMITED', 'PROVIDER_UNAVAILABLE', 'PROVIDER_TIMEOUT', 'PROVIDER_NETWORK_ERROR',
        'PROVIDER_AUTH_FAILED', 'PROVIDER_BAD_REQUEST', 'PROVIDER_RESPONSE_INVALID', 'PROVIDER_CONTENT_BLOCKED',
        'AUDIO_UNSUPPORTED', 'AUDIO_TOO_LONG', 'AI_DISABLED', 'INTERNAL_ERROR'));
