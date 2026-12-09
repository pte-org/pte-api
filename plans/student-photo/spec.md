# Spec: Student photo for proctor roll-call

**Date:** 2026-12-09
**Status:** Ready

---

## Problem Statement
Proctors take attendance from a roster showing only name and email, so they cannot visually confirm the person present is the enrolled student. Hosts need to store one photo per student and have it shown to the proctor of every session the student is assigned to.

---

## User Stories

- **[P1]** As a host, I want to upload, replace and delete one photo per student on the student management page so that each student has a reference photo.
  Accepted when: uploading a JPG/PNG ≤ 5 MB on a student row saves it and the row shows the photo; replacing keeps exactly one photo per student.

- **[P1]** As a host, I want students without a photo to be unselectable when I build an exam's student list so that no one without a photo is assigned.
  Accepted when: in the create-exam picker and the add-students modal, a student with no photo is listed but their checkbox is disabled with the reason "Missing photo", and select-all never adds them.

- **[P1]** As a host, I want the server to refuse assigning a student without a photo through any path so that imports or API calls cannot bypass the UI.
  Accepted when: `enrollStudent`, `bulkEnroll`, `bulkEnrollPublishedExam` and class-source assign each reject or exclude a photo-less student with reason `MISSING_PHOTO`, and publish preflight reports them.

- **[P1]** As a proctor, I want to see each student's photo on the attendance roster and enlarge it by clicking so that I can compare faces when marking attendance.
  Accepted when: each roster row shows a thumbnail; clicking opens a larger view; a student row never appears without a photo for a newly assigned student.

- **[P2]** As a host, I want to see which students are missing a photo and filter by it so that I know who to upload for.
  Accepted when: the student management list shows a "Missing photo" badge and a filter that returns only those students.

- **[P3]** _(out of scope — noted for future)_ Bulk/zip upload of photos matched by student code; face matching; private/signed delivery.

---

## Functional Requirements

1. FR-01: A student has at most one photo, shared across all exams; stored as a Cloudinary media asset of new type `STUDENT_PHOTO` in its own folder.
2. FR-02: Only a host of the student's tenant can upload, replace or delete the photo. Allowed types: `image/jpeg`, `image/png`; max size 5 MB; others are rejected with a validation error.
3. FR-03: Public photo id must be unguessable (random, not derived from student id, email or code).
4. FR-04: The tenant student list API exposes `hasPhoto` and a thumbnail URL per student.
5. FR-05: Add `MISSING_PHOTO` to `AudienceDecisionReason`; `AudienceResolver` marks photo-less students EXCLUDED with it, and preflight counts them as a blocking issue.
6. FR-06: `EnrollmentService.enrollStudent`, `bulkEnroll`, `bulkEnrollPublishedExam` and `SessionClassSourceService.assign` refuse photo-less students with `MISSING_PHOTO`.
7. FR-07: `AttendanceRowView` carries `photoThumbnailUrl` and `photoUrl`; `AttendanceQueryService` fills them. Only host and proctors of that session can read the roster (existing authorization).
8. FR-08: Deleting a photo is refused (`PHOTO_IN_USE`) while the student is enrolled in a session that is not yet finished; replacing is always allowed.
9. FR-09: Picker rows for photo-less students are disabled with reason text, using the same mechanism as busy students (`AudienceStudent.missingPhoto`); `toggleStudent` and select-all ignore them.
10. FR-10: Roster thumbnail uses a Cloudinary transform (~96 px); enlarged view uses ~600 px.

---

## Non-Functional Requirements

- Performance: roster of 200 students loads with thumbnails only (≤ 10 KB each); no extra request per row.
- Security: only host of the tenant may write; public link accepted by the user but id is random and only thumbnails are shown in lists; server-side type and size validation (not trusting client MIME).
- Availability: a failed Cloudinary upload must leave the student's previous photo intact.

---

## Success Criteria

- [ ] Upload accept/reject: JPG/PNG ≤ 5 MB accepted; a 5.1 MB file, a GIF and a PDF are rejected (automated test).
- [ ] Zero photo-less students can be enrolled via any of the 4 enrollment paths (one test per path).
- [ ] Preflight lists photo-less audience members under `MISSING_PHOTO`.
- [ ] Roster shows a thumbnail for 100% of enrolled students in a seeded session.
- [ ] Delete photo of an enrolled student returns `PHOTO_IN_USE`; replace succeeds.
- [ ] Picker test: a photo-less student is disabled and excluded from select-all.

---

## Out of Scope

- Bulk/zip photo upload and import.
- Face recognition or automatic matching.
- Signed/private image delivery.
- Students uploading their own photo.
- Migrating or auto-generating photos for existing students.
- Photo on the exam-taking app (pte-app).

---

## Assumptions

- Hosts accept that existing seed/imported students are unselectable until a photo is uploaded.
- One photo per student is enough for roll-call; no history of previous photos is kept (old asset is removed on replace).
- Tenant-web student management page already lists students per tenant and can host an upload control.
- Photo on `User` (single reference to a `MediaAsset`) fits the identity module boundary; if module rules forbid it, store in `media`/a new `student_photo` table instead.

---

## Resolved during planning (2026-12-09)

- FR-08 "not yet finished" = `SessionStatus` in {DRAFT, READY, SCHEDULED, OPEN}. CLOSED and CANCELLED sessions do not block deletion. Checked against `session/domain/enums/SessionStatus.java`.
