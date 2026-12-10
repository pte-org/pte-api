# Phase 5: Web UI (pte-web, tenant-web)

**Stories:** all P1 UI + P2 filter · **Depends on:** Phases 2, 3, 4

## Goal
Host uploads photos one by one on the student management page, sees who is missing one, cannot pick them in exam student lists; proctor sees thumbnails on the roster and enlarges on click.

## Changes
- `packages/api-client`: `UserResponse` gains `hasPhoto`, `photoThumbnailUrl`; `AttendanceRow` gains `photoThumbnailUrl`, `photoUrl`; functions `requestStudentPhotoUpload`, `bindStudentPhoto`, `removeStudentPhoto` (reuse the existing objects upload helper used by question media; add `STUDENT_PHOTO` kind).
- Student management page (`app/(dashboard)/host/students/page.tsx` → `StudentSearchView.tsx`, a `DataTable<StudentRosterRow>` with columns name/email/class/program/status and **no actions column today**; keep files under the repo size limit, Vietnamese copy in `messages/…Vi.ts`):
  - New photo column (thumbnail or "missing" badge) and an action in that cell: upload / replace / remove (file input, client-side check JPG/PNG ≤ 5 MB for fast feedback only), one student at a time. Extract into its own component since `StudentSearchView` is already large.
  - "Missing photo" filter wired to the server `photoStatus` param from Phase 2 (list is paged, so not client-side).
  - Show `PHOTO_IN_USE` as a readable message.
- Create-exam / add-students picker:
  - `useAudienceStudentPicker.ts`: `AudienceStudent.missingPhoto = !student.hasPhoto`; exclude from `selectableStudents`, make `toggleStudent` ignore (same pattern as `busy`), add `missingPhotoSelectedCount` only if a pre-existing selection can contain them (e.g. class-source sources).
  - `AudienceStudentPicker.tsx`: locked row + reason line "Missing photo" next to the busy reason; `CREATE_EXAM_WIZARD_TEXT` gets the copy.
  - Surface a server `MISSING_PHOTO` rejection from `useEnrollExistingStudents` as a readable message (race: photo removed or list stale), no class-source UI since none exists.
- Attendance roster (`AttendanceRosterTable.tsx`): thumbnail column, click opens a lightbox with `photoUrl`; placeholder avatar when null.

## Tests
- Picker: photo-less student disabled, not added by select-all, shows reason.
- Roster table: renders thumbnail, opens enlarged view on click, placeholder when missing.
- Student page: filter returns only missing-photo students; upload error states.
- `pnpm` typecheck + unit tests for `tenant-web` and `api-client` pass.

## Done when
Typecheck and the unit tests above pass. The user does the visual/manual check (I will tell them exactly which screens).

## Execution Log (2026-12-09)
Done in `pte-web`:
- `api-client`: `hasPhoto` on `UserResponse`/`StudentRosterRow`, `photoThumbnailUrl`/`photoUrl` on attendance rows, `photoStatus` roster param, `setStudentPhoto`/`removeStudentPhoto`, `uploadStudentPhoto` (Cloudinary direct upload, sends `allowed_formats` back, confirms only after Cloudinary accepts), `MISSING_PHOTO` audience reason, error messages (en + vi) for `MISSING_PHOTO`, `PHOTO_IN_USE`, `STUDENT_PHOTO_NOT_FOR_USER`.
- `tenant-web` new `features/studentPhoto/`: `StudentPhotoThumb` (face crop, click opens `Modal` with the large photo, initial-letter placeholder), `StudentPhotoCell` (thumbnail or "No photo" badge, upload/replace/remove, client check JPG/PNG ≤ 5 MB, one file at a time, server errors via `errorMessage`), text hook + constants, vi copy under `tenant.studentPhoto.*`.
- Students page: photo column, "Photo" filter (All / Has / Missing) wired to the server `photoStatus`; `useUploadStudentPhoto`/`useRemoveStudentPhoto` invalidate roster + users.
- Picker: `AudienceStudent.missingPhoto`; photo-less students are locked (not ticked, not added by select-all, can be unticked if already picked) with the reason line; `AUDIENCE_MISSING_PHOTO` preflight message (en + vi).
- Proctor/host attendance roster: photo column using `StudentPhotoThumb` (rows come straight from the roster query, no receipt-row merge exists, so photos are never dropped).
- Tests: 2 new files/hook tests (`StudentPhotoThumb`, upload/remove hooks, `photoStatus` key, picker photo-less case) plus two fixtures fixed for the required `hasPhoto`. Tenant-web 1269 tests, api-client 982 tests, `tsc` for tenant-web/vendor-web/ui and eslint on touched files all pass (one pre-existing unused-var warning in `ManageStudentsModal`).

Deviations / notes:
- `AddStudentForm`/`RosterImport` (the only callers of `useEnrollRosterAccounts`) are not mounted on any page, so no UI path creates a photo-less enrollment; nothing to change.
- `StudentSearchView.tsx` was already over 300 lines (573); this phase adds ~33 lines and puts all new logic in `features/studentPhoto`.
- Plain `<img>` (with the repo's existing eslint-disable) because Cloudinary URLs are not in `next.config` `remotePatterns`.
- Not covered by automated tests: the file-chooser client checks in `StudentPhotoCell`, the lightbox open-on-click, and the real Cloudinary upload. These need the manual check below (and `V79` applied).
- `V79` is still unapplied locally; no browser run done.

### UI revision (2026-12-10, user request)
- Students table shows only the round avatar (pencil badge); upload/replace/remove moved into a full-screen dark viewer (`StudentPhotoViewer`, large circular photo). The "No photo" badge was removed.
- The attendance roster uses the same viewer, read-only.
- `StudentRosterRowResponse`/`StudentRosterRow` gained `photoUrl` so the viewer is not upscaling the 96px thumbnail.
