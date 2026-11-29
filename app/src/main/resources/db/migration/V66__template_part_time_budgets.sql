-- Reading and Listening are timed as whole parts: the template stores one time per part instead of the exam summing
-- each item's prep and response seconds. An attempt copies the two values when it starts, so editing a template later
-- never moves a running attempt. NULL means "not set": runtime then falls back to the per-item sum it used before.
ALTER TABLE exam_definitions
    ADD COLUMN reading_seconds INTEGER,
    ADD COLUMN listening_seconds INTEGER,
    ADD CONSTRAINT exam_definitions_reading_seconds_check CHECK (reading_seconds IS NULL OR reading_seconds >= 60),
    ADD CONSTRAINT exam_definitions_listening_seconds_check CHECK (listening_seconds IS NULL OR listening_seconds >= 60);

ALTER TABLE exam_attempts
    ADD COLUMN reading_budget_seconds INTEGER,
    ADD COLUMN listening_budget_seconds INTEGER;

-- Existing templates keep the time they gave each part before: the sum of its items' prep and response seconds at
-- their largest count. A part whose items sum to under a minute (rows left at 0) takes its window maximum instead
-- (Pearson's 30 min Reading, 39 min Listening when the template has no window),
-- which is the case that used to give the part no time at all.
WITH part_sums AS (
    SELECT i.exam_definition_id,
           i.section,
           SUM((i.prep_seconds + i.response_seconds) * i.max_count) AS seconds
    FROM exam_definition_items i
    WHERE i.section IN ('READING', 'LISTENING')
    GROUP BY i.exam_definition_id, i.section
)
UPDATE exam_definitions d
SET reading_seconds = COALESCE(d.reading_seconds, (
        SELECT CASE WHEN p.seconds >= 60 THEN p.seconds ELSE COALESCE(d.reading_max_seconds, 1800) END
        FROM part_sums p WHERE p.exam_definition_id = d.id AND p.section = 'READING')),
    listening_seconds = COALESCE(d.listening_seconds, (
        SELECT CASE WHEN p.seconds >= 60 THEN p.seconds ELSE COALESCE(d.listening_max_seconds, 2340) END
        FROM part_sums p WHERE p.exam_definition_id = d.id AND p.section = 'LISTENING'));
