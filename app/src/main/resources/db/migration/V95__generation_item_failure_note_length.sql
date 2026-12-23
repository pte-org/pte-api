-- A question no round got through review fails with every criterion the last review failed, each with the
-- reviewer's note: 300 characters held one sentence, not that list.
ALTER TABLE question_generation_job_items ALTER COLUMN failure_note TYPE VARCHAR(2000);
