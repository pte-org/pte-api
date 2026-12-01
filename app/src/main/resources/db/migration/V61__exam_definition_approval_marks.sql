-- Phase 02 (FR-05): Approval marks for exam definitions
-- These fields track who approved a template and when, enabling conditional activation.
-- approved_at is set when an ACADEMIC_MANAGER approves a PENDING_APPROVAL template.
-- Backfill: templates already ACTIVE/RETIRED are considered approved (approved_by stays NULL for legacy).

ALTER TABLE exam_definitions ADD COLUMN approved_at TIMESTAMPTZ NULL;
ALTER TABLE exam_definitions ADD COLUMN approved_by UUID NULL;

-- Backfill: Mark templates that are already ACTIVE or RETIRED as approved.
-- This prevents breaking existing production templates; approved_by remains NULL
-- to indicate the approval predates the system change.
UPDATE exam_definitions
SET approved_at = updated_at
WHERE status IN ('ACTIVE', 'RETIRED')
  AND approved_at IS NULL;
