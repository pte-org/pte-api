-- One reference photo per student, shown to the proctor on the attendance roster. The photo itself is a media_objects
-- row (purpose STUDENT_PHOTO); this column only points at it by public id, with no foreign key across modules.
-- Existing accounts have no photo until a host uploads one.
ALTER TABLE users ADD COLUMN photo_media_public_id uuid;

-- The roster reads students through this view, so it exposes the photo pointer too. The new column goes last:
-- CREATE OR REPLACE VIEW can only append columns.
CREATE OR REPLACE VIEW identity_student_directory AS
 SELECT u.id,
    u.public_id,
    u.email,
    u.full_name,
    u.student_code,
    u.phone,
    u.status,
    u.created_at,
    u.organization_id AS tenant_id,
    u.deleted,
    u.username,
    u.must_change_password,
    u.photo_media_public_id
   FROM users u
     JOIN user_roles ur ON ur.user_id = u.id AND ur.role::text = 'STUDENT'::text
  WHERE u.organization_id IS NOT NULL;
