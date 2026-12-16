package com.pte.media;

import com.pte.media.dto.response.PresignedDownloadResponse;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.media.internal.service.CloudinaryMediaService;
import com.pte.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * The only door other modules use to reach {@code media}. The repository stays
 * in {@code internal/}.
 *
 * <p>Starts with the one method known to have cross-module callers coming:
 * attempt (Phase 07) resolving a pinned audio prompt's playback URL, and
 * scoring (Phase 08) reading it back for grading. Upload and completion stay
 * internal — only the owning author's browser calls those through
 * {@code MediaController} directly.
 */
@Service
public class MediaService {

    private final CloudinaryMediaService cloudinaryMediaService;

    @Autowired
    public MediaService(CloudinaryMediaService cloudinaryMediaService) {
        this.cloudinaryMediaService = cloudinaryMediaService;
    }

    /** Trusted application call — {@code tenantId} must come from the caller's own verified context, never from request input it merely forwards. */
    public PresignedDownloadResponse presignGet(UUID mediaPublicId, long ttlSeconds, UUID tenantId) {
        return cloudinaryMediaService.resolveForTrustedCaller(mediaPublicId, ttlSeconds, tenantId);
    }

    /** Trusted tenant-scoped bulk resolution for already-authorized answer and prompt media references. */
    public Map<UUID, PresignedDownloadResponse> presignGetAll(
            Collection<UUID> mediaPublicIds, long ttlSeconds, UUID tenantId) {
        return cloudinaryMediaService.resolveForTrustedCallers(mediaPublicIds, ttlSeconds, tenantId);
    }

    /**
     * Measured audio length of each given media object that has one. Lengths are not sensitive, but callers must
     * only pass references they already read from content they are allowed to see.
     */
    public Map<UUID, Integer> durationSeconds(Collection<UUID> mediaPublicIds) {
        return cloudinaryMediaService.durationSeconds(mediaPublicIds);
    }

    /**
     * Playback link for a student's own saved practice recording. The caller must already have verified that the
     * session and item belong to the student; this checks the media's owner, purpose, session/item binding and
     * upload state, and answers {@code MediaNotFoundException} for anything else. Works for any session state.
     */
    public PresignedDownloadResponse presignOwnedPracticeResponseAudio(UUID mediaPublicId, UUID sessionPublicId,
            UUID itemPublicId, CurrentUser owner, long ttlSeconds) {
        return cloudinaryMediaService.presignOwnedPracticeResponseAudio(
                mediaPublicId, sessionPublicId, itemPublicId, owner, ttlSeconds);
    }

    /** Throws unless the upload is a finished student photo of {@code tenantId}. */
    public void validateStudentPhoto(UUID mediaPublicId, UUID tenantId) {
        cloudinaryMediaService.validateStudentPhoto(mediaPublicId, tenantId);
    }

    /** Thumbnail and enlarged links of each given student photo of {@code tenantId}; ids without a photo are left out. */
    public Map<UUID, StudentPhotoUrls> studentPhotoUrls(Collection<UUID> mediaPublicIds, UUID tenantId) {
        return cloudinaryMediaService.studentPhotoUrls(mediaPublicIds, tenantId);
    }

    /** Removes a student photo at Cloudinary and in the database; unknown ids are ignored, failures are only logged. */
    public void deleteStudentPhoto(UUID mediaPublicId, UUID tenantId) {
        cloudinaryMediaService.deleteStudentPhoto(mediaPublicId, tenantId);
    }

    public void validateAuthoringMedia(UUID mediaPublicId, String assetKind, CurrentUser caller) {
        cloudinaryMediaService.validateAuthoringMedia(mediaPublicId, assetKind, caller, null);
    }

    /** As {@link #validateAuthoringMedia}, for a reviewer: the media must belong to the item's author, not the caller. */
    public void validateReviewedMedia(UUID mediaPublicId, String assetKind, CurrentUser caller, UUID authorPublicId) {
        cloudinaryMediaService.validateAuthoringMedia(mediaPublicId, assetKind, caller, authorPublicId);
    }

    /**
     * Server-side generation and upload of media (audio or image).
     * Creates a completed MediaAsset in Cloudinary and returns its public id.
     * Used by generation pipeline for AI-synthesized content.
     *
     * @param bytes media content
     * @param contentType MIME type (e.g., "audio/wav" or "image/png")
     * @param assetKind categorization ("AUDIO_PROMPT" or "IMAGE_PROMPT")
     * @param pool pool of the question the file is for ("EXAM" or "PRACTICE"), which picks its folder
     * @param owner current user who owns the asset
     * @return UUID of the created media asset
     */
    public UUID storeGenerated(byte[] bytes, String contentType, String assetKind, String pool, CurrentUser owner) {
        return cloudinaryMediaService.storeGenerated(bytes, contentType, assetKind, pool, owner);
    }

    /**
     * Removes media that {@code owner} generated (audio or image of an AI-generated question) from Cloudinary and the
     * database; unknown ids are ignored.
     */
    public void deleteGenerated(UUID mediaPublicId, CurrentUser owner) {
        cloudinaryMediaService.deleteGenerated(mediaPublicId, owner);
    }
}
