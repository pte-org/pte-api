-- Practice speaking is heard by Azure Speech only, as in the exam; the model that reads the transcript and writes the
-- feedback is the practice scoring model (PRACTICE_SCORING_TEXT). A model bound to practice speaking is dropped:
-- models bound there did not hear audio and answered silence with the passage they were given.

-- A model backup is dropped.
UPDATE ai_feature_bindings binding
SET backup_provider_id = NULL,
    backup_model = NULL,
    version = binding.version + 1
FROM ai_providers provider
WHERE binding.feature = 'PRACTICE_SCORING_AUDIO'
  AND provider.id = binding.backup_provider_id
  AND provider.kind <> 'AZURE_SPEECH';

-- A model main connection gives way to the Azure backup; without one the feature is unbound and uses the exam's Azure.
UPDATE ai_feature_bindings binding
SET provider_id = binding.backup_provider_id,
    model = NULL,
    backup_provider_id = NULL,
    backup_model = NULL,
    version = binding.version + 1
FROM ai_providers provider
WHERE binding.feature = 'PRACTICE_SCORING_AUDIO'
  AND provider.id = binding.provider_id
  AND provider.kind <> 'AZURE_SPEECH';

-- Bumped so running instances reload their connections.
UPDATE ai_config_revision SET revision = revision + 1 WHERE id = 1;
