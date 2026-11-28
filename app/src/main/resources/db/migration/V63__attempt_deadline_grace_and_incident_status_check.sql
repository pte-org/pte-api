-- Platform setting for exam answer grace period (in seconds).
-- Default is 120 seconds. Reading a missing setting inside a transaction marks
-- that transaction for rollback, so we seed it here.

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'exam_answer_grace_seconds', '120',
       'Seconds after the exam end time during which answer saves are still accepted (default 120); later saves are rejected and the sweeper submits the attempt'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'exam_answer_grace_seconds');

-- Add CHECK constraint on exam_incidents status column.
-- Uses NOT VALID initially and must be validated after confirming prod data.
-- To validate on prod after checking data with SELECT DISTINCT status FROM exam_incidents:
-- ALTER TABLE exam_incidents VALIDATE CONSTRAINT check_exam_incidents_valid_status;

ALTER TABLE exam_incidents
  ADD CONSTRAINT check_exam_incidents_valid_status
  CHECK (status IN ('NEW', 'IN_PROGRESS', 'ESCALATED', 'RESOLVED', 'CLOSED'))
  NOT VALID;
