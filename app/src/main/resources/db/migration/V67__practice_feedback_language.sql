-- The language the student had the practice screens in when they asked for scoring ("vi" or "en"). The AI writes its
-- feedback, tips and per-criterion reasons in it. NULL for answers scored before this column existed: the stored
-- prompt then decides, as it did before.
ALTER TABLE practice_responses
    ADD COLUMN feedback_language VARCHAR(2),
    ADD CONSTRAINT practice_responses_feedback_language_check
        CHECK (feedback_language IS NULL OR feedback_language IN ('vi', 'en'));
