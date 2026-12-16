package com.pte.media.internal.service;

import com.pte.media.domain.MediaAsset;
import com.pte.media.domain.enums.MediaStatus;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.media.internal.exception.MediaNotFoundException;
import com.pte.media.internal.exception.MediaNotYetUploadedException;
import com.pte.media.internal.repository.MediaAssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Checks, links and removes the reference photos of students. */
class CloudinaryStudentPhotos {

    private static final Logger LOGGER = LoggerFactory.getLogger(CloudinaryStudentPhotos.class);
    private static final String UPLOAD_SEGMENT = "/upload/";
    private static final String THUMBNAIL_TRANSFORM = "c_fill,g_face,w_96,h_96,f_auto,q_auto";
    private static final String LARGE_TRANSFORM = "c_limit,w_600,f_auto,q_auto";

    private final MediaAssetRepository repository;
    private final CloudinaryAssetDestroyer destroyer;

    CloudinaryStudentPhotos(MediaAssetRepository repository, CloudinaryAssetDestroyer destroyer) {
        this.repository = repository;
        this.destroyer = destroyer;
    }

    /** The upload must exist in this organization, be a finished student photo, and not be somebody else's media. */
    void validate(UUID mediaPublicId, UUID tenantId) {
        MediaAsset media = repository.findByPublicIdAndTenantId(mediaPublicId, tenantId)
                .filter(MediaAccessGuard::isStudentPhoto)
                .orElseThrow(MediaNotFoundException::new);
        if (media.getStatus() != MediaStatus.UPLOADED || media.getSecureUrl() == null) {
            throw new MediaNotYetUploadedException();
        }
    }

    /** Links of each given finished photo of this organization; ids without one are left out. */
    Map<UUID, StudentPhotoUrls> urls(Collection<UUID> mediaPublicIds, UUID tenantId) {
        Map<UUID, StudentPhotoUrls> urls = new HashMap<>();
        if (mediaPublicIds == null || mediaPublicIds.isEmpty() || tenantId == null) {
            return urls;
        }
        for (MediaAsset media : repository.findAllForTrustedTenant(mediaPublicIds, tenantId)) {
            if (MediaAccessGuard.isStudentPhoto(media) && media.getStatus() == MediaStatus.UPLOADED
                    && media.getSecureUrl() != null && media.getSecureUrl().contains(UPLOAD_SEGMENT)) {
                urls.put(media.getPublicId(), new StudentPhotoUrls(
                        transformed(media.getSecureUrl(), THUMBNAIL_TRANSFORM),
                        transformed(media.getSecureUrl(), LARGE_TRANSFORM)));
            }
        }
        return urls;
    }

    /**
     * Removes the file at Cloudinary and its row. A failure is logged and the row kept, so the unused-media purge can
     * remove it later; the caller's own change is never undone by it.
     */
    void delete(UUID mediaPublicId, UUID tenantId) {
        repository.findByPublicIdAndTenantId(mediaPublicId, tenantId)
                .filter(MediaAccessGuard::isStudentPhoto)
                .ifPresent(media -> {
                    try {
                        if (destroyer.destroy(media)) {
                            repository.delete(media);
                        }
                    } catch (RuntimeException ex) {
                        LOGGER.warn("Could not remove student photo {}: {}", mediaPublicId,
                                ex.getClass().getSimpleName());
                    }
                });
    }

    private static String transformed(String secureUrl, String transform) {
        return secureUrl.replaceFirst(UPLOAD_SEGMENT, UPLOAD_SEGMENT + transform + "/");
    }
}
