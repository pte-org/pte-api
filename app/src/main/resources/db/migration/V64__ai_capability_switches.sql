-- AI capability switches and practice scoring configuration.
-- Switches default to true (platform keeps existing behavior until Admin toggles).
-- Reading a missing setting inside a transaction marks that transaction for rollback,
-- so we seed all 6 settings here.

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'ai_question_generation_enabled', 'true',
       'Enable or disable AI question generation (true/false); when disabled, jobs and previews are rejected with AI_GENERATION_DISABLED'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'ai_question_generation_enabled')
UNION ALL
SELECT gen_random_uuid(), now(), now(), false, 'ai_exam_scoring_enabled', 'true',
       'Enable or disable AI exam scoring (true/false); when disabled, scoring attempts fail with retryable reason'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'ai_exam_scoring_enabled')
UNION ALL
SELECT gen_random_uuid(), now(), now(), false, 'ai_practice_scoring_enabled', 'true',
       'Enable or disable AI practice scoring (true/false); when disabled, scoring attempts fail with retryable reason'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'ai_practice_scoring_enabled')
UNION ALL
SELECT gen_random_uuid(), now(), now(), false, 'ai_chat_enabled', 'true',
       'Enable or disable AI chat (true/false); when disabled, chat requests return a suspension message and do not consume quota'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'ai_chat_enabled')
UNION ALL
SELECT gen_random_uuid(), now(), now(), false, 'practice_scoring_rate_limit_per_minute', '10',
       'Maximum number of practice scores allowed per minute (default 10); controls rate limiting for concurrent AI scoring requests'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'practice_scoring_rate_limit_per_minute')
UNION ALL
SELECT gen_random_uuid(), now(), now(), false, 'practice_scoring_max_retries', '2',
       'Maximum number of retry attempts for practice scoring failures (default 2); applies to transient AI failures'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'practice_scoring_max_retries');
