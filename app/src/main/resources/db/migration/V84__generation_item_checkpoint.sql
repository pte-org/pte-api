-- Numbered after dev's V80-V83. Some databases ran this as V80 before the renumber, so every column is IF NOT EXISTS.
-- What a running question has finished (its draft, review and media), so a paused or step-held job goes on from the
-- next step instead of writing the question again.
ALTER TABLE question_generation_job_items ADD COLUMN IF NOT EXISTS checkpoint TEXT;

-- Step by step: a job stops after each step (written, reviewed, media made) and waits for Continue. It waits as a
-- PENDING job with held_at set, keeping its place in the batch. held_stage says where ("index:STAGE");
-- continue_stage is a Continue that came before the job got there, so the job does not stop there.
ALTER TABLE question_generation_jobs ADD COLUMN IF NOT EXISTS step_by_step BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE question_generation_jobs ADD COLUMN IF NOT EXISTS held_at TIMESTAMPTZ;
ALTER TABLE question_generation_jobs ADD COLUMN IF NOT EXISTS held_stage VARCHAR(40);
ALTER TABLE question_generation_jobs ADD COLUMN IF NOT EXISTS continue_stage VARCHAR(40);
ALTER TABLE question_generation_batches ADD COLUMN IF NOT EXISTS step_by_step BOOLEAN NOT NULL DEFAULT FALSE;
