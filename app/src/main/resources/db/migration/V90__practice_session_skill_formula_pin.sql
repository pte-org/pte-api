-- The skill score formula version a practice session is estimated with is pinned on the session when it completes, so
-- activating another formula no longer changes the scores of finished attempts (a published exam report already keeps
-- its formula in its snapshot).
ALTER TABLE practice_sessions ADD COLUMN skill_formula_public_id uuid;

-- Sessions completed before this migration were shown with the ACTIVE formula; pin them to it, so the scores students
-- see today stay as they are. A session left empty (no ACTIVE formula at this point) keeps using the active version.
UPDATE practice_sessions
SET skill_formula_public_id = (SELECT public_id FROM skill_score_formulas WHERE status = 'ACTIVE' AND deleted = FALSE)
WHERE status = 'COMPLETED';
