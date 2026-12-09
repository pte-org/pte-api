# Plan: Student photo for proctor roll-call

**Spec:** [spec.md](spec.md) · **Brainstorm:** [../reports/261209-student-photo-brainstorm.md](../reports/261209-student-photo-brainstorm.md)
**Mode:** Hard (multi-module, security-sensitive, 5 phases) · **Test:** default
**Status:** Code complete, 2026-12-09 (Phases 1-5 done; V79 unapplied, manual UI check pending)

## Design in one paragraph
One photo per student is a Cloudinary `MediaAsset` of new kind `STUDENT_PHOTO`, referenced by a nullable `users.photo_media_public_id` (no cross-module FK). The host uploads with the existing 3-step flow (`POST /api/v1/objects` → Cloudinary → `POST /objects/{id}/complete`) and then binds it with `PUT /api/v1/users/{publicId}/photo`. Session code never reads `media`; it asks identity (public `StudentIdentityView`) for `hasPhoto`/thumbnail URL, and identity asks session through a shared port whether a photo is still in use (delete guard). Missing-photo enforcement is a new `AudienceDecisionReason.MISSING_PHOTO` applied in `AudienceResolver` plus the four enrollment paths; the web picker mirrors the busy-student lock.

## Phases
| # | Phase | Stories | Depends on | Status |
|---|---|---|---|---|
| 1 | [Media + identity storage](phase-01-media-identity-storage.md) | P1 upload/replace/delete | - | Done |
| 2 | [Photo in user APIs + delete guard](phase-02-user-api-delete-guard.md) | P1 upload/delete, P2 filter | 1 | Done |
| 3 | [Missing-photo enforcement](phase-03-missing-photo-enforcement.md) | P1 block (server) | 2 | Done |
| 4 | [Roster photo for proctor](phase-04-attendance-roster-photo.md) | P1 proctor view | 2 | Done |
| 5 | [Web UI](phase-05-web-ui.md) | all P1 + P2 | 2, 3, 4 | Done |

Phases 3 and 4 are independent after 2 and can be cooked in either order.

## Key decisions
- Upload authorization: `HOST_ADMIN` of the student's tenant only; new branch in `CloudinaryUploadRequester` (currently only academic authors and students pass).
- Accepted types `image/jpeg`, `image/png`; max 5 MB (new `MediaConstants.MAX_STUDENT_PHOTO_BYTES`); also re-checked in `complete` (size/format reported by Cloudinary) so the client cannot lie.
- Cloudinary folder `…/student-photos`, public id = random UUID of the media row (already unguessable; not derived from user id).
- Thumbnail/large URL are Cloudinary transforms of the stable `secure_url` (`c_fill,g_face,w_96,h_96` and `w_600`); no extra request per row.
- Replace = upload new, bind, then delete the old asset after the DB commit; failure to delete the old asset is logged, never fails the request.
- Delete refused with `PHOTO_IN_USE` while the student is enrolled in a session in {DRAFT, READY, SCHEDULED, OPEN}.

## Risks
| Risk | Mitigation |
|---|---|
| Public link is permanent and unrevocable | Accepted by user. Random ids, thumbnails only in lists, delete removes the Cloudinary asset. |
| Existing students all lack photos and become unselectable | Accepted. Phase 5 adds a "Missing photo" badge + filter so the host can see who needs one. |
| Photo uploaded after generation changes eligible set → regeneration (`AUDIENCE_CHANGED_REQUIRES_REGENERATION`) | Existing behavior; delete guard (Phase 2) prevents the opposite flip. Message surfaced in UI. |
| Identity ↔ session ↔ media module cycles (`ModuleStructureTest`) | Ports in `shared`, `MediaService` as the only media door. Verified by running `ModuleStructureTest` in every backend phase. |
| `MISSING_PHOTO` breaks existing enroll tests/seeds | Phase 3 updates fixtures; local flow-test seed gets photos or the test data builder defaults `hasPhoto=true`. |
| Hibernate/Flyway: new migration V79 | Backup per `db-backups` convention before applying; additive nullable column, no data rewrite. |

## UI parity rule (from the user)
Backend capability is only in scope if a screen can reach it. Checked so far: the web only sends `STUDENT` audience sources, so class-source UI is out; the student page is `StudentRosterRow`-based, so the roster endpoint, not `UserResponse`, carries the missing-photo filter. Re-check each phase's UI claim against the code before cooking it.

## Verification (overall)
Maps to spec success criteria: upload accept/reject test (P1), four enrollment-path tests (P3), preflight test (P3), roster thumbnail test (P4), delete-guard test (P2), picker test (P5). No UI or API manual checks are claimed; the user does manual UI testing.

## Session Notes
- 2026-12-09 — Phase 1 (storage) coded and tested: 75 tests green incl. `ModuleStructureTest`. Added an identity `MediaReferenceSource` so the media purge never deletes photos in use. `V79` written, not applied. Paused for user approval (hard mode) before Phase 2.
- 2026-12-09 — Phase 2 (APIs + delete guard) coded and tested: 54 tests green incl. `ModuleStructureTest` (enrollment now allowed to use media). Roster gets `hasPhoto`/`photoThumbnailUrl`/`photoStatus`; delete refused with `PHOTO_IN_USE` while the student is in a DRAFT/READY/SCHEDULED/OPEN session. `UserResponse` only has `hasPhoto`; `StudentIdentityView.hasPhoto` moved to Phase 3. `V79` still unapplied. Paused for user approval before Phase 3.
- 2026-12-09 — Phase 3 (server enforcement) coded and tested: session + identity + `ModuleStructureTest` green. `MISSING_PHOTO` excludes in the audience resolver, blocks publish preflight (`AUDIENCE_MISSING_PHOTO`) and is thrown (409) by every enroll path. Deviations: all paths throw instead of skip, `findStudentPublicIdsWithPhoto` replaces `StudentIdentityView.hasPhoto`. `V79` still unapplied. Paused for user approval before Phase 4.
- 2026-12-09 — Phase 4 (proctor roster photo) coded and tested: session + proctoring + `ModuleStructureTest` green. `AttendanceRowView` has `photoThumbnailUrl`/`photoUrl`, filled in `AttendanceCoordinatorService` through the new `identity.StudentPhotoLookupService` (one batch per page). Receipt rows carry null photos, Phase 5 must keep the roster row's photo when merging. `V79` still unapplied. Paused for user approval before Phase 5.
- 2026-12-09 — Phase 5 (web UI) coded and tested: tenant-web 1269 + api-client 982 tests, tsc clean. Photo column/filter/upload on Students page, locked photo-less rows in the picker, photo column in the attendance roster. Not run in a browser; `V79` still unapplied.
