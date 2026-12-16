-- Activating a rubric version no longer asks for a reason: the diff the approver confirms is the record of the change.
ALTER TABLE scoring_rubric_activation_audits DROP COLUMN IF EXISTS reason;
