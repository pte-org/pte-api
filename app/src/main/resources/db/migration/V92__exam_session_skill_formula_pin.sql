-- Each exam is scored with the skill score formula that was ACTIVE when its paper was generated, as its rubric
-- version already is. Sessions generated before this keep the column empty and are scored with the ACTIVE formula.
ALTER TABLE exam_sessions ADD COLUMN skill_formula_public_id uuid;
