# Phase 2: Photo in user APIs + delete guard

**Stories:** P1 delete safely, P2 missing-photo filter · **Depends on:** Phase 1

## Goal
Clients and other modules can see whether a student has a photo; deleting a photo that a live session depends on is refused.

## Changes
- `UserResponse`: add `boolean hasPhoto` and `String photoThumbnailUrl` (null when none). Update every constructor call (`UserService` mapper, tests). Thumbnail via `MediaService.studentPhotoUrls`, resolved in bulk for the `list()` endpoint (one call, not per user).
- **Student management page reads a different API.** `StudentSearchView` renders `StudentRosterRow` from `GET /api/v1/student-roster` (`enrollment` module, `StudentRosterRowResponse`), not `UserResponse`. Add `hasPhoto` + `photoThumbnailUrl` to `StudentRosterRowResponse` and a `photoStatus` filter (`MISSING` | `HAS`) to the roster query so the "missing photo" filter is server-side (the list is paged). The create-exam picker reads `UserResponse` (via `useTenantStudents`), so both DTOs need the fields. Verify how `enrollment` reaches identity/media without a cycle (use `StudentIdentityView`, below).
- `StudentIdentityView` (identity public API used by other modules): add `hasPhoto`, so `session` never touches `media`. Batch lookup by ids for the audience/roster code.
- `shared/...` new port `StudentPhotoUsagePort { boolean isStudentInUnfinishedSession(UUID studentPublicId, UUID tenantId); }` implemented in `session` (query `ExamRegistrationRepository` joined to `ExamSession.status IN (DRAFT, READY, SCHEDULED, OPEN)`; cancelled registrations excluded if such a state exists).
- `UserService.removeStudentPhoto`: call the port; throw `PhotoInUseException` → error code `PHOTO_IN_USE` (409) when true. Replace is never guarded.

## Tests
- Delete refused while enrolled in each of DRAFT/READY/SCHEDULED/OPEN; allowed for CLOSED/CANCELLED and for students with no enrollment.
- Replace succeeds while enrolled.
- `list()` returns `hasPhoto` and thumbnail; one media lookup for N users.
- `ModuleStructureTest` green.

## Done when
Tests above pass; `UserResponse` change compiles across all modules.

## Execution Log

### What was implemented
- `UserResponse` gained a last `boolean hasPhoto` (set in `UserMapper`). No thumbnail, no bulk media lookup in `list()`.
- Roster API (what the student management page actually reads): `StudentRosterRowResponse` gained `hasPhoto` + `photoThumbnailUrl`; `GET /api/v1/student-roster` takes `photoStatus` = `ALL` | `HAS` | `MISSING` (default ALL, anything else is `InvalidStudentRosterQueryException`), applied in both the page and the count query. Thumbnails are resolved with one `MediaService.studentPhotoUrls` call per page.
- The `identity_student_directory` view got `photo_media_public_id` as its last column in three places: `V79__student_photo.sql`, `db/dev-seed/000-postgres-objects.sql`, and the view created in `StudentRosterRepositoryTest`.
- Delete guard: new port `com.pte.shared.StudentPhotoUsagePort`, implemented by `com.pte.session.SessionStudentPhotoUsageService` over `ExamRegistrationRepository.existsInUnfinishedSession` (registration not deleted and not EXCLUDED, session not deleted and in DRAFT/READY/SCHEDULED/OPEN, same tenant). `StudentPhotoService.removePhoto` throws `StudentPhotoInUseException` (409, `PHOTO_IN_USE`) after the "no photo, nothing to do" return; `setPhoto` (replace) is never guarded.
- `enrollment/package-info.java` now allows `media` and `media::response` (`ModuleStructureTest` rejected the roster's media call otherwise; media does not depend on enrollment, so no cycle).

### Deviations
- `UserResponse` carries only `hasPhoto`. The only screen that shows a thumbnail is the roster, so a thumbnail plus bulk lookup in `users.list()` would be backend nothing can reach (UI-parity rule).
- `StudentIdentityView.hasPhoto` is deferred to Phase 3, where `session` first needs it for `MISSING_PHOTO`.
- Port name/location: `com.pte.shared.StudentPhotoUsagePort.isInUnfinishedSession` (plan said `isStudentInUnfinishedSession`); the view change lives in V79 (still unapplied) rather than a separate migration.

### Test results
`./mvnw -pl app test` on: `ExamRegistrationPhotoUsageTest` (9: every `SessionStatus`, EXCLUDED, no registration, other tenant), `SessionStudentPhotoUsageServiceTest` (2), `StudentRosterRepositoryTest` (4, incl. HAS/MISSING filter + count), `StudentRosterQueryServicePhotoTest` (4: hasPhoto/thumbnail, one media lookup per page, unresolved media, photoStatus parsing/invalid), `UserMapperPhotoTest` (1), `StudentPhotoServiceTest` (12, +2 for the guard and for replace-while-enrolled), `UserStatusEndpointTest` (2), `CloudinaryStudentPhotoTest` (15), `StudentPhotoMediaReferenceServiceTest` (2), `ModuleStructureTest` (3): 54 tests, 0 failures. Full suite not yet run.

### Remaining / not verified
- `V79` still **not applied**; the roster view change only takes effect locally after the migration (the dev-seed file is for the local-schema profile). Take a `db-backups` dump and get the user's OK first.
- No screen consumes `hasPhoto`, `photoThumbnailUrl`, `photoStatus` or `PHOTO_IN_USE` yet (Phase 5).
