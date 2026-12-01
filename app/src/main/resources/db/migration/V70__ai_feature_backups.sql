-- Every AI feature gets a backup of its own instead of one shared backup (BACKUP_TEXT / BACKUP_PICTURE).
-- Practice speaking becomes a feature (PRACTICE_SCORING_AUDIO) instead of the ai_practice_speech_azure switch.

ALTER TABLE ai_feature_bindings
    ADD COLUMN backup_provider_id bigint REFERENCES ai_providers (id),
    ADD COLUMN backup_model character varying(100);

ALTER TABLE ai_feature_bindings DROP CONSTRAINT ck_ai_feature_bindings_feature;

-- The shared text backup becomes the backup of every text feature that is bound.
UPDATE ai_feature_bindings target
SET backup_provider_id = shared.provider_id,
    backup_model = shared.model,
    version = target.version + 1
FROM ai_feature_bindings shared
WHERE shared.feature = 'BACKUP_TEXT'
  AND target.feature IN ('GENERATION_GENERATOR', 'GENERATION_REVIEWER', 'CHAT', 'SCORING_TEXT',
                         'PRACTICE_SCORING_TEXT');

-- The picture backup drew with the text backup's provider: keep that provider and the picture model.
UPDATE ai_feature_bindings target
SET backup_provider_id = text_backup.provider_id,
    backup_model = picture_backup.model,
    version = target.version + 1
FROM ai_feature_bindings picture_backup
JOIN ai_feature_bindings text_backup ON text_backup.feature = 'BACKUP_TEXT'
WHERE picture_backup.feature = 'BACKUP_PICTURE'
  AND target.feature = 'GENERATION_PICTURE';

-- Practice speaking heard by Azure: bind it to the exam's Azure provider, so nothing changes for the admin.
INSERT INTO ai_feature_bindings (public_id, created_at, updated_at, deleted, feature, provider_id, model, version)
SELECT gen_random_uuid(), now(), now(), false, 'PRACTICE_SCORING_AUDIO', exam_audio.provider_id, NULL, 0
FROM ai_feature_bindings exam_audio
JOIN platform_settings setting ON setting.setting_key = 'ai_practice_speech_azure' AND setting.value = 'true'
WHERE exam_audio.feature = 'SCORING_AUDIO'
  AND exam_audio.provider_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM ai_feature_bindings WHERE feature = 'PRACTICE_SCORING_AUDIO');

DELETE FROM ai_feature_bindings WHERE feature IN ('BACKUP_TEXT', 'BACKUP_PICTURE');
DELETE FROM platform_settings WHERE setting_key = 'ai_practice_speech_azure';

ALTER TABLE ai_feature_bindings ADD CONSTRAINT ck_ai_feature_bindings_feature CHECK (feature IN (
    'GENERATION_GENERATOR', 'GENERATION_REVIEWER', 'GENERATION_PICTURE', 'SPEECH_SYNTHESIS', 'CHAT',
    'SCORING_TEXT', 'SCORING_AUDIO', 'PRACTICE_SCORING_TEXT', 'PRACTICE_SCORING_AUDIO'));

-- Bumped so running instances reload their connections.
UPDATE ai_config_revision SET revision = revision + 1 WHERE id = 1;
