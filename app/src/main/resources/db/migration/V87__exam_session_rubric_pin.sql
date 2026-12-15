-- The scoring rubric version an exam is marked with is pinned on the exam (session) when its paper is generated, not on
-- the template it was built from. Sessions created before this column keep it empty and fall back to the pin of their
-- template, then to the active version, which is how they were marked until now.
ALTER TABLE exam_sessions ADD COLUMN rubric_version_public_id uuid;
