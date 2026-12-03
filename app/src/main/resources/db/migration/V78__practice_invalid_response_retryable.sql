-- A reply the AI broke (cut off, not JSON, out of the schema) was recorded as PROVIDER_REJECTED, which may never be
-- scored again, so an answer hit by a dropped connection stayed locked. Such failures now get their own, retryable
-- code. The stored code cannot tell them apart from an auth or bad-request rejection, so every failed answer still
-- under it is unlocked; the retry limit (scoring_attempts) still applies, so each costs at most the retries left.
UPDATE practice_responses
SET scoring_failure_code = 'PROVIDER_RESPONSE_INVALID'
WHERE scoring_status = 'FAILED'
  AND scoring_failure_code = 'PROVIDER_REJECTED';
