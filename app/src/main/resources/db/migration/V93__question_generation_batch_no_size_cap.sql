-- A generation batch has no size cap of its own any more: only the daily limits (per person and system-wide) bound
-- it. V53 created the 1..500 CHECK on total_requested inline, so it is found by its definition, not by name.
DO $$
DECLARE
    c TEXT;
BEGIN
    FOR c IN
        SELECT con.conname
        FROM pg_constraint con
        WHERE con.conrelid = 'question_generation_batches'::regclass
          AND con.contype = 'c'
          AND pg_get_constraintdef(con.oid) LIKE '%total_requested%'
    LOOP
        EXECUTE format('ALTER TABLE question_generation_batches DROP CONSTRAINT %I', c);
    END LOOP;
END $$;

ALTER TABLE question_generation_batches ADD CONSTRAINT ck_qgen_batches_total_requested CHECK (total_requested >= 1);

-- A batch row is cut into as many jobs as the batch runs at once, so without a batch cap one job may hold more than
-- 500 questions. V77 named this CHECK, so it is replaced by name. A single job outside a batch stays capped in code.
ALTER TABLE question_generation_jobs DROP CONSTRAINT IF EXISTS ck_qgen_jobs_requested_count;
ALTER TABLE question_generation_jobs ADD CONSTRAINT ck_qgen_jobs_requested_count CHECK (requested_count >= 1);

-- The batch-size setting no longer exists.
DELETE FROM platform_settings WHERE setting_key = 'question_generation_max_items_per_batch';
