# Phase 1: Media + identity storage

**Stories:** P1 upload / replace / delete a photo · **Testing:** default

## Goal
A host can obtain a signed upload for a student photo, complete it, and bind/unbind it to a student. No enforcement yet.

## Changes
- `V79__student_photo.sql`: `ALTER TABLE users ADD COLUMN photo_media_public_id uuid NULL;` (additive, no FK across modules). Check the highest migration first (V78 at planning time) and take a backup before applying.
- `media/internal/constant/MediaConstants.java`: `STUDENT_PHOTO` asset kind, `MAX_STUDENT_PHOTO_BYTES = 5 MB`, folder constant.
- `CloudinaryFolders`: `studentPhotos()` folder.
- `CloudinaryUploadRequester.requestUpload`: new branch for `STUDENT_PHOTO`; require `HOST_ADMIN` (via `accessGuard.deny` otherwise); content types limited to `image/jpeg`, `image/png`; size ≤ 5 MB; folder `studentPhotos()`; keep `CloudinaryDeliveryType.UPLOAD`. Extract the branching into a small helper so the class stays under the repo's 300-line limit.
- `CloudinaryMediaService.completeUpload`: for `STUDENT_PHOTO`, re-check bytes/format reported by Cloudinary and reject otherwise (delete the asset).
- `MediaService` (public door): `validateStudentPhoto(mediaPublicId, tenantId)` (exists, completed, kind, tenant), `studentPhotoUrls(Collection<UUID>)` returning thumbnail + large URL, `deleteStudentPhoto(mediaPublicId, tenantId)`.
- `identity`: `User.photoMediaPublicId` field; `UserService.setStudentPhoto(publicId, mediaPublicId, caller)` and `removeStudentPhoto(publicId, caller)`; only HOST_ADMIN of the same tenant; target must be a STUDENT. On replace, delete the old asset after commit (`TransactionSynchronization`/event), log on failure.
- `UserController`: `PUT /api/v1/users/{publicId}/photo` body `{mediaPublicId}`; `DELETE /api/v1/users/{publicId}/photo`.

## Tests
- Requester: JPG 5 MB accepted; 5.1 MB, GIF, PDF rejected; non-host (examiner/student/proctor) denied.
- `UserService`: bind, replace (old asset deleted), cross-tenant denied, non-student target rejected, media from another tenant rejected.
- `ModuleStructureTest` still green.

## Done when
`./gradlew test` (with the repo's local compose conventions) passes for the new tests and `ModuleStructureTest`.

## Execution Log

### What was implemented
- Media: `STUDENT_PHOTO` asset kind, 5 MB limit, `student-photos` folder; the upload request signs `allowed_formats=jpg,png` so Cloudinary refuses other formats itself; completion re-checks the reported format (jpg/jpeg/png); `CloudinaryStudentPhotos` (validate, thumbnail + large URLs, delete) behind new `MediaService` methods; `StudentPhotoUrls` DTO. `CloudinaryUploadResponse` gained a last `allowedFormats` field (9-arg constructor kept, passes null).
- Identity: `V79__student_photo.sql` + `User.photoMediaPublicId`; `StudentPhotoService` (new class, keeps `UserService` under the line limit) with `setPhoto` / `removePhoto`: HOST_ADMIN of the same tenant only, target must be a STUDENT, old file deleted after commit, audit entries; `PUT` / `DELETE /api/v1/users/{publicId}/photo` (host only).
- `StudentPhotoMediaReferenceService` (a `MediaReferenceSource`) plus `UserRepository.findUsedPhotoMediaIds`, so the unused-media purge never removes a photo that a user still names (not in the original plan; needed because photos are images under the purge's root folder).

### Deviations
- Content-type/format check lives in the requester and verifier directly rather than a new helper class; both stayed under the line limit.
- The reference-source class was added (see above).
- Build tool is Maven (`./mvnw`), not Gradle as the "Done when" line says.

### Test results
`./mvnw -pl app test` on `CloudinaryStudentPhotoTest` (15), `StudentPhotoServiceTest` (10), `StudentPhotoMediaReferenceServiceTest` (2), `CloudinaryMediaServiceTest` (16), `CloudinaryUploadVerifierTest` (27), `UserStatusEndpointTest` (2), `ModuleStructureTest` (3): 75 tests, 0 failures. Full suite not yet run.

### Remaining / not verified
- `V79` is written but **not applied** to any database; take a `db-backups` dump and ask the user before applying it locally.
- No real Cloudinary upload was exercised; the `allowed_formats` signature is verified only against our own signing helper. Check once with a real upload in Phase 5 (the web helper must also send `allowed_formats` in the form).
- Phase 1 endpoints have no UI yet (UI parity: reached from Phase 5).
