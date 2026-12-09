# Phase 3: Missing-photo enforcement (server)

**Stories:** P1 server refuses photo-less students · **Depends on:** Phase 2

## Goal
No path can assign a student without a photo to an exam; preflight reports them.

## Changes
- `AudienceDecisionReason`: add `MISSING_PHOTO`.
- `AudienceResolver`: after existing checks, a member with `!hasPhoto` becomes EXCLUDED with `MISSING_PHOTO` (batch-load `hasPhoto` via `StudentIdentityView`, no N+1). Check `changedAfterGeneration` (line ~189) still behaves: a photo added later grows the eligible set → existing regeneration message.
- `ExamPublishService.preflightInternal`: map `MISSING_PHOTO` exclusions to a blocking issue (own issue code, e.g. `AUDIENCE_MISSING_PHOTO`, listing counts), consistent with how `blockedCount` / `AUDIENCE_CONFLICT_BLOCKED` is built.
- `EnrollmentService.enrollStudent` / `bulkEnroll` / `bulkEnrollPublishedExam` and `SessionClassSourceService.assign`: single-student and explicit paths throw `StudentPhotoMissingException` (`MISSING_PHOTO`, 422/409 matching sibling exceptions); bulk and class-source paths follow their existing partial-result convention (skip + report reason per student, like other exclusion reasons) rather than failing the whole batch. Decide per path by mirroring how `ALREADY_ASSIGNED` is handled there.
- **UI parity (checked 2026-12-09):** the web only emits `STUDENT` sources (`useAudienceStudentPicker`, `AddExamStudentsModal`); there is no class-source UI. `SessionClassSourceService.assign` still gets the guard because the backend path exists, but no web work is needed or planned for it. The only web enrollment callers are the picker/`AddExamStudentsModal` (`useEnrollExistingStudents`) and `useEnrollRosterAccounts` (used by `AddStudentForm`/`RosterImport`, which are exported from `features/examoperations/components` but not mounted by any page I found; confirm at cook time). New accounts from those flows have no photo, so they would be skipped with `MISSING_PHOTO`; leave as is and mention in the cook report.
- Test fixtures: default test students get a photo; seed for the local flow-test (`project_flow_test_seed`) must set photos or those students become unselectable. Note this for the user; no DB writes without their OK.

## Tests (one per path, spec success criterion)
enrollStudent, bulkEnroll, bulkEnrollPublishedExam, class-source assign each reject/exclude a photo-less student; preflight reports `MISSING_PHOTO`; a student with a photo still enrolls.

## Done when
All four paths + preflight tests pass; existing enrollment/preflight tests updated and green; `ModuleStructureTest` green.

## Execution Log

### What was implemented
- `AudienceDecisionReason.MISSING_PHOTO`. `AudienceResolver` looks up the photo set once for the whole audience and excludes a still-ELIGIBLE member without a photo with `MISSING_PHOTO`. Earlier reasons keep priority and a photo-less student takes no seat in the capacity count.
- `IdentityService.findStudentPublicIdsWithPhoto(tenantId, publicIds)` (backed by `IdentityMemberQuery`): active STUDENT accounts of the tenant that have a photo; one repository query.
- `StudentPhotoMissingException` (409, `MISSING_PHOTO`). `EnrollmentService.requireReferencePhotos` is called in `enrollStudent` and in `bulkEnrollLocked` (only for the newly added students), so `bulkEnroll`, `bulkEnrollPublishedExam` and `SessionClassSourceService.assign` (which delegates to `bulkEnroll` on SCHEDULED exams) are all covered. A DRAFT class-source assign only records the source; the audience resolver excludes the student later.
- `ExamPublishService.preflightInternal` adds issue `AUDIENCE_MISSING_PHOTO` when any audience member has reason `MISSING_PHOTO`.
- Existing tests that mock `IdentityService` now default to "everyone has a photo" (lenient stub).

### Deviations
- Bulk and class-source paths **throw** `MISSING_PHOTO` for the whole batch instead of skip-and-report. Reason: they run in one transaction after the audience was already generated (the resolver excludes photo-less students), so a photo-less student reaching them means the audience is stale; failing is safer than silently enrolling fewer students.
- `IdentityService.findStudentPublicIdsWithPhoto` replaces the planned `StudentIdentityView.hasPhoto`: no view/DTO change across modules.
- The preflight issue is derived from `audience.members()`, so no DTO change; it has no per-student counts.

### Test results
`./mvnw -pl app test` on `com.pte.session.**.*Test`, `com.pte.identity.**.*Test` and `ModuleStructureTest`: 0 failures (657 run on the first full pass, 4 skipped as before). New: `AudienceMissingPhotoTest` (3), `EnrollmentServiceTest` (+4: single, bulk, already-enrolled not rechecked, published bulk), `ExamWorkflowServicesTest` (+1: preflight blocks and nobody is enrolled), `SessionClassSourceServiceReassignTest` (+1: class assign with a photo-less student fails, no source saved), `IdentityServiceTest` (+2: active students with photo only; empty input never queries).

### Remaining / not verified
- No screen shows `MISSING_PHOTO` / `AUDIENCE_MISSING_PHOTO` yet (Phase 5 needs labels).
- `useEnrollRosterAccounts` / `AddStudentForm` / `RosterImport` create photo-less accounts, so enrolling them now fails with `MISSING_PHOTO`; confirm they are unmounted in Phase 5.
- Local flow-test seed students have no photo and will be unselectable until photos are uploaded (no DB writes done).
- `V79` still **not applied**.
