-- V79 made a student without a photo an excluded audience member (reason MISSING_PHOTO) but left this check as it
-- was, so preflight failed with a 500 instead of naming the student. The list matches AudienceDecisionReason.
ALTER TABLE exam_registrations DROP CONSTRAINT IF EXISTS exam_registrations_reason_check;
ALTER TABLE exam_registrations ADD CONSTRAINT exam_registrations_reason_check CHECK (reason IN (
    'DUPLICATE_SOURCE', 'ALREADY_ASSIGNED', 'ALREADY_STARTED', 'SCHEDULE_OVERLAP',
    'OUTSIDE_TENANT', 'CAPACITY_EXCEEDED', 'MISSING_PHOTO'));
