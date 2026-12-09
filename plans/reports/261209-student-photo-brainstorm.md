# Brainstorm: Student photo for proctor roll-call

**Date:** 2026-12-09
**Outcome:** Agreed approach, spec at `plans/student-photo/spec.md`

## Problem
Proctors mark attendance from a roster of name + email only. There is no way to tell, by eye, that the person in the room is the enrolled student. Hosts want to store one photo per student and have the proctor see it on the roster of the session the student is assigned to.

## Decisions (made by the user)
| Topic | Decision |
|---|---|
| Who uploads | Host of the tenant, from the student management page in tenant-web |
| Cardinality | 1 photo per student, shared by every exam |
| Upload mode | One by one (no bulk/zip import) |
| Who views | Host + proctors of that exam session |
| Delivery | Public Cloudinary link |
| Proctor use | Visual comparison only; no face matching |
| Roster display | Small thumbnail in the roster row, enlarge on click |
| Missing photo | Student cannot be assigned to an exam |
| Where blocked | UI (picker rows greyed out, like the busy-student lock) **and** backend (new `MISSING_PHOTO` reason) |
| File rules | JPG/PNG, max 5 MB |
| Existing students | No migration; they show "missing photo" and the host fills in over time |

## Scouting findings
- **Busy-student lock is UI only.** `SessionAvailabilityService.availability` returns busy students, `useAudienceStudentPicker` marks them `busy`, `AudienceStudentPicker` disables the checkbox. The backend never rejects a busy student (only proctors via `requireProctorFree`). Copying that alone would leave `bulkEnroll`, `bulkEnrollPublishedExam` and `SessionClassSourceService.assign` open, hence the backend rule.
- **Backend entry points to guard:** `EnrollmentService.enrollStudent`, `bulkEnroll`, `bulkEnrollPublishedExam`, `SessionClassSourceService.assign`, and `ExamPublishService.preflightInternal` (via `AudienceResolver` EXCLUDED + a new `AudienceDecisionReason`).
- **Regeneration trap.** `AudienceResolver.changedAfterGeneration` compares the eligible set with the generated audience. A student who loses a photo (delete) after generation would flip the audience and force regeneration. Mitigation: deleting a photo is refused while the student is in an upcoming/open session; replacing is always allowed.
- **Media module fit.** `MediaConstants` has prompt/response media types and folders only; `CloudinaryUploadRequester` authorizes academic authors and students. A new `STUDENT_PHOTO` type + folder and a host-authorized upload path are needed.
- **Attendance roster.** `AttendanceRowView` and `AttendanceQueryService` (JDBC over `identity_staff_student_search_view`) carry no photo; add a thumbnail URL there. `AttendanceRosterTable.tsx` renders the roster.
- **Picker.** Add `missingPhoto` to `AudienceStudent`; the tenant student list endpoint must expose `hasPhoto`.

## Risks accepted / noted
- **Public link is permanent.** Anyone with the URL can view a student's face photo; deleting the Cloudinary asset is the only revocation. Accepted by the user for simplicity; use unguessable public ids (not student id/email) and thumbnails only in the roster.
- **Existing data has no photos** → those students are unselectable until the host uploads. Mitigated by a "missing photo" filter/badge on the student management page.
- **One-by-one upload** is slow for a large class; bulk upload is explicitly deferred (P3).
- Photo uploaded after exam generation changes the eligible set → regeneration required (existing behavior, surfaced to host).

## Options considered
1. **Photo on `User` (single `photo_media_id`)** — chosen. Simple, matches "1 photo for all exams".
2. Photo per `ExamRegistration` — rejected: duplicates, contradicts the shared-photo decision.
3. Signed/private delivery — rejected by user for simplicity (public link).

## Next step
`/ck:plan plans/student-photo/spec.md`
