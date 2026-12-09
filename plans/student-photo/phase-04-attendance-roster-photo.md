# Phase 4: Roster photo for proctor

**Stories:** P1 proctor sees photo on roster · **Depends on:** Phase 2 (independent of Phase 3)

## Goal
`GET` attendance roster rows carry the student's thumbnail and enlarged URL.

## Changes
- `AttendanceRowView`: add `photoThumbnailUrl`, `photoUrl` (nullable). Update all constructors and `AttendanceSnapshotFactory` if it builds rows.
- `AttendanceQueryService`: after the JDBC roster query, collect student public ids and resolve URLs in one batch through the identity public view (the `identity_staff_student_search_view` stays name/email only; do not join `media` in SQL across modules).
- Authorization unchanged: existing roster endpoint already limits to host + proctors of that session; add a test proving a proctor of another session and a student get no roster.
- Update the web API client type in Phase 5.

## Tests
Roster for a seeded session returns a thumbnail URL for every enrolled student; a student without a photo (legacy enrolment) returns null fields without error; unauthorized roles still denied; one batched lookup (no per-row calls).

## Done when
Tests pass; `ModuleStructureTest` green.

## Execution Log

### What was implemented
- `AttendanceRowView` gained `photoThumbnailUrl` and `photoUrl` (last two fields, nullable). `AttendanceQueryService` (SQL page) and `AttendanceSnapshotFactory` (command receipts) set them to null; they carry no names either.
- New public `com.pte.identity.StudentPhotoLookupService.findPhotoUrls(tenantId, studentIds) -> Map<studentId, StudentPhotoUrls>`: one account query plus one `MediaService.studentPhotoUrls` call; absent for students without a photo, for non-students, for suspended accounts, and for a photo whose media is gone.
- `AttendanceCoordinatorService.getAttendanceRoster` (proctoring, which already enriches names and attempt activity) calls it once per page and fills the two fields. A lookup failure is swallowed like the name/attempt lookups, so a photo outage never takes down the roster or attendance marking.
- Authorization unchanged: controller is `HOST_ADMIN`/`PROCTOR` only; `AttendanceQueryService` requires the proctor to be assigned to that session.

### Deviations
- The plan put the lookup in `AttendanceQueryService`; it is in `AttendanceCoordinatorService` instead. Reason: `session` would otherwise need a new dependency on `identity`/`media`, and the coordinator already joins identity data onto rows.
- Receipt/command rows (`AttendanceSnapshotFactory`) have null photo fields. Phase 5 must keep the photo from the already-loaded roster row when it merges a receipt row (check how the web merges them).

### Test results
`./mvnw -pl app test` on `com.pte.session.**.*Test`, `com.pte.proctoring.**.*Test`, `StudentPhotoLookupServiceTest`, `ModuleStructureTest`: 0 failures. New: `StudentPhotoLookupServiceTest` (3), `AttendanceCoordinatorPhotoTest` (2: photos on rows with nulls for a legacy student and one batched lookup; lookup failure still returns the roster), `AttendanceQueryServiceAccessTest` (1: a proctor of another session gets `ProctorNotAssignedException` and nothing is queried). `AttendanceCoordinatorServiceTest` updated for the new constructor argument.

### Remaining / not verified
- No real Cloudinary URL has been produced locally yet (V79 unapplied, no photo uploaded); the thumbnail/enlarged URLs are only unit-tested.
- Web API client type and UI come in Phase 5.
