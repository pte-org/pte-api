-- Rejecting a skill score formula no longer takes a reason.
ALTER TABLE skill_score_formulas DROP COLUMN rejection_reason;
