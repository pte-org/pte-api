-- A batch is cut into as many jobs as it runs at once, instead of jobs of at most "questions per run" (10):
-- 60 questions over 3 parallel runs become three jobs of 20. The per-run setting goes, a job may ask for up to the
-- batch hard cap (500), and the parallel runs of one batch get their own setting, at most the platform's.

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'question_generation_max_concurrent_jobs_per_batch', '3',
       'Generation jobs of one batch that may run at the same time'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings
                  WHERE setting_key = 'question_generation_max_concurrent_jobs_per_batch');

UPDATE platform_settings
SET description = 'Generation jobs that may run at the same time across the platform',
    updated_at  = now()
WHERE setting_key = 'question_generation_max_concurrent_jobs';

DELETE FROM platform_settings WHERE setting_key = 'question_generation_max_items_per_job';

-- V34 declared the 1..10 CHECK inline, so its name is generated; drop it by what it checks.
DO $$
DECLARE
    constraint_name text;
BEGIN
    FOR constraint_name IN
        SELECT con.conname
        FROM pg_constraint con
        WHERE con.conrelid = 'question_generation_jobs'::regclass
          AND con.contype = 'c'
          AND pg_get_constraintdef(con.oid) LIKE '%requested_count%'
    LOOP
        EXECUTE format('ALTER TABLE question_generation_jobs DROP CONSTRAINT %I', constraint_name);
    END LOOP;
END $$;

ALTER TABLE question_generation_jobs
    ADD CONSTRAINT ck_qgen_jobs_requested_count CHECK (requested_count BETWEEN 1 AND 500);
