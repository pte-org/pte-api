-- The picture settings move from the picture prompt's "Image Settings" section to the generation limits on the AI
-- overview page. The values are those the shipped prompt carried (2 attempts, ask first). Each row is added only when
-- missing.
INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'question_generation_max_image_attempts', '2',
       'Times an AI-painted Describe Image picture is tried before giving up'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'question_generation_max_image_attempts');

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'question_generation_image_fallback_to_chart', 'false',
       'When an AI picture fails every attempt: true makes the question again as a chart, false asks first'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'question_generation_image_fallback_to_chart');
