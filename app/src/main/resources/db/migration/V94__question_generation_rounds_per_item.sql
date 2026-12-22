-- The per-question AI allowance is set in write-review rounds, the unit an admin reads, instead of raw AI calls.
-- One round needs up to 5 calls (QUESTION_GEN_MAX_CALLS_PER_ROUND), so the stored calls become their whole rounds:
-- 40 calls are 8 rounds. The pipeline still counts calls: it uses rounds times the calls one round may need.
UPDATE platform_settings
SET setting_key = 'question_generation_max_rounds_per_item',
    value       = CASE
                      WHEN value ~ '^[0-9]+$' THEN LEAST(40, GREATEST(1, value::int / 5))::text
                      ELSE '8'
                  END,
    description = 'Write-review rounds one generated question may use before it stops being rewritten',
    updated_at  = now()
WHERE setting_key = 'question_generation_max_calls_per_item'
  AND NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'question_generation_max_rounds_per_item');

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'question_generation_max_rounds_per_item', '8',
       'Write-review rounds one generated question may use before it stops being rewritten'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'question_generation_max_rounds_per_item');

DELETE FROM platform_settings WHERE setting_key = 'question_generation_max_calls_per_item';
