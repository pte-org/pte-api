-- A practice session pins, when it starts, the skill score formula and the scoring rubric in force, so a version
-- activated later never changes how its answers are scored (even one scored or retried later) or its estimate, as an
-- exam session keeps the rubric pinned when its paper is generated (V87). Sessions that already exist get the versions
-- in force now; an empty pin is read as the ACTIVE version.
ALTER TABLE practice_sessions ADD COLUMN skill_formula_public_id uuid;
ALTER TABLE practice_sessions ADD COLUMN rubric_version_public_id uuid;

UPDATE practice_sessions
SET skill_formula_public_id = (SELECT public_id FROM skill_score_formulas WHERE status = 'ACTIVE' AND deleted = FALSE)
WHERE skill_formula_public_id IS NULL;

UPDATE practice_sessions
SET rubric_version_public_id = (SELECT public_id FROM scoring_rubric_versions WHERE status = 'ACTIVE' AND deleted = FALSE)
WHERE rubric_version_public_id IS NULL;
