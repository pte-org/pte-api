package com.pte.media.internal.service;

import com.pte.media.domain.MediaAsset;
import com.pte.media.domain.enums.CloudinaryDeliveryType;
import com.pte.media.internal.constant.MediaConstants;
import com.pte.media.internal.dto.request.CloudinaryUploadRequest;
import com.pte.media.internal.dto.response.CloudinaryUploadResponse;
import com.pte.media.internal.exception.UnsupportedContentTypeException;
import com.pte.media.internal.repository.MediaAssetRepository;
import com.pte.shared.practice.PracticeMediaBindingPort;
import com.pte.shared.practice.PracticeMediaConstants;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityCapability;
import com.pte.shared.security.SecurityPolicy;
import com.pte.shared.security.SecurityRoles;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

/** Authorizes a direct upload, reserves its media row and returns the signed Cloudinary upload parameters. */
class CloudinaryUploadRequester {

    private static final Set<String> STUDENT_PHOTO_TYPES = Set.of(MediaConstants.IMAGE_JPEG, MediaConstants.IMAGE_PNG);

    private final MediaAssetRepository repository;
    private final CloudinaryRequestSigner signer;
    private final MediaAccessGuard accessGuard;
    private final PracticeMediaBindingPort practiceMediaBindingService;
    private final CloudinaryFolders folders;
    private final long signatureTtlSeconds;
    private final Clock clock;

    CloudinaryUploadRequester(MediaAssetRepository repository, CloudinaryRequestSigner signer,
            MediaAccessGuard accessGuard, PracticeMediaBindingPort practiceMediaBindingService,
            CloudinaryFolders folders, long signatureTtlSeconds, Clock clock) {
        this.signatureTtlSeconds = signatureTtlSeconds;
        this.repository = repository;
        this.signer = signer;
        this.accessGuard = accessGuard;
        this.practiceMediaBindingService = practiceMediaBindingService;
        this.folders = folders;
        this.clock = clock;
    }

    CloudinaryUploadResponse requestUpload(CloudinaryUploadRequest request, CurrentUser caller) {
        if (MediaConstants.STUDENT_PHOTO.equals(request.assetKind())) {
            return requestStudentPhotoUpload(request, caller);
        }
        boolean authoringMedia = isAuthoringAssetKind(request.assetKind());
        boolean studentResponse = MediaConstants.STUDENT_RESPONSE_AUDIO.equals(request.assetKind());
        if (authoringMedia && !isPlatformAuthor(caller)) {
            accessGuard.deny(caller, MediaConstants.ACADEMIC_DRAFT_WRITE_REQUIRED_FOR_QUESTION_MEDIA);
        }
        if (studentResponse && !caller.hasRole(SecurityRoles.STUDENT)) {
            accessGuard.deny(caller, MediaConstants.STUDENT_REQUIRED_FOR_RESPONSE_AUDIO);
        }
        if (!authoringMedia && !studentResponse) {
            throw new UnsupportedContentTypeException();
        }
        // Official exam attempts upload unbound response audio; only a request that
        // claims a practice binding must prove it against the live practice item.
        boolean practiceResponse = studentResponse && hasPracticeBinding(request);
        if (practiceResponse) {
            requirePracticeBinding(request);
            practiceMediaBindingService.assertCanUseResponseAudio(
                    request.practiceSessionId(), request.practiceItemId(), caller);
        }
        validateContentType(request.contentType(), request.assetKind());
        long maxBytes = !studentResponse ? MediaConstants.MAX_AUTHORING_BYTES
                : practiceResponse ? MediaConstants.MAX_PRACTICE_RESPONSE_BYTES
                        : MediaConstants.MAX_SUBMISSION_BYTES;
        if (request.sizeBytes() == null || request.sizeBytes() <= 0
                || request.sizeBytes() > maxBytes) {
            throw new UnsupportedContentTypeException();
        }
        long timestamp = clock.instant().getEpochSecond();
        String resourceType = CloudinaryMediaService.IMAGE_TYPES.contains(request.contentType()) ? "image" : "video";
        UUID mediaPublicId = UUID.randomUUID();
        String publicId = mediaPublicId.toString();
        String folder = !studentResponse ? folders.questions(request.pool())
                : practiceResponse ? folders.practiceRecordings() : folders.examAnswers();
        String cloudinaryPublicId = folder + "/" + publicId;
        // Cloudinary defaults to the public `upload` delivery type. Keep the
        // signed upload small and let public media use its stable secure URL.
        String signature = signer.sign("folder=" + folder + "&public_id=" + publicId + "&timestamp=" + timestamp);

        MediaAsset media = new MediaAsset();
        media.setPublicId(mediaPublicId);
        media.setTenantId(caller.tenantId());
        media.setOwnerPublicId(caller.userId());
        media.setContentType(request.contentType());
        media.setAudioPrompt(MediaConstants.AUDIO_PROMPT.equals(request.assetKind()));
        media.setStorageKey(cloudinaryPublicId);
        media.setCloudinaryPublicId(cloudinaryPublicId);
        media.setCloudinaryResourceType(resourceType);
        media.setCloudinaryDeliveryType(CloudinaryDeliveryType.UPLOAD);
        media.setSizeBytes(request.sizeBytes());
        if (practiceResponse) {
            media.setPracticeSessionPublicId(request.practiceSessionId());
            media.setPracticeItemPublicId(request.practiceItemId());
            media.setPurpose(request.purpose());
        }
        repository.save(media);

        String uploadUrl = "https://api.cloudinary.com/v1_1/%s/%s/upload".formatted(signer.cloudName(),
                resourceType);
        return new CloudinaryUploadResponse(media.getPublicId(), cloudinaryPublicId, uploadUrl, signer.apiKey(),
                String.valueOf(timestamp),
                signature, folder, resourceType, signatureTtlSeconds);
    }

    /**
     * A host uploads one reference photo of a student. Only JPEG and PNG up to 5 MB are allowed, and the signature
     * carries {@code allowed_formats} so Cloudinary itself refuses anything else even if the client lies about the type.
     */
    private CloudinaryUploadResponse requestStudentPhotoUpload(CloudinaryUploadRequest request, CurrentUser caller) {
        if (caller == null || caller.tenantId() == null || !caller.hasRole(SecurityRoles.HOST_ADMIN)) {
            accessGuard.deny(caller, MediaConstants.HOST_REQUIRED_FOR_STUDENT_PHOTO);
        }
        if (!STUDENT_PHOTO_TYPES.contains(request.contentType())
                || request.sizeBytes() == null
                || request.sizeBytes() <= 0
                || request.sizeBytes() > MediaConstants.MAX_STUDENT_PHOTO_BYTES) {
            throw new UnsupportedContentTypeException();
        }
        long timestamp = clock.instant().getEpochSecond();
        UUID mediaPublicId = UUID.randomUUID();
        String folder = folders.studentPhotos();
        String cloudinaryPublicId = folder + "/" + mediaPublicId;
        // Cloudinary signs the parameters in alphabetical order.
        String signature = signer.sign("allowed_formats=" + MediaConstants.STUDENT_PHOTO_ALLOWED_FORMATS
                + "&folder=" + folder + "&public_id=" + mediaPublicId + "&timestamp=" + timestamp);

        MediaAsset media = new MediaAsset();
        media.setPublicId(mediaPublicId);
        media.setTenantId(caller.tenantId());
        media.setOwnerPublicId(caller.userId());
        media.setContentType(request.contentType());
        media.setStorageKey(cloudinaryPublicId);
        media.setCloudinaryPublicId(cloudinaryPublicId);
        media.setCloudinaryResourceType("image");
        media.setCloudinaryDeliveryType(CloudinaryDeliveryType.UPLOAD);
        media.setSizeBytes(request.sizeBytes());
        media.setPurpose(MediaConstants.STUDENT_PHOTO_PURPOSE);
        repository.save(media);

        return new CloudinaryUploadResponse(mediaPublicId, cloudinaryPublicId,
                "https://api.cloudinary.com/v1_1/%s/image/upload".formatted(signer.cloudName()), signer.apiKey(),
                String.valueOf(timestamp), signature, folder, "image", signatureTtlSeconds,
                MediaConstants.STUDENT_PHOTO_ALLOWED_FORMATS);
    }

    private void validateContentType(String contentType, String assetKind) {
        boolean allowed = MediaConstants.IMAGE_PROMPT.equals(assetKind)
                ? CloudinaryMediaService.IMAGE_TYPES.contains(contentType)
                : MediaConstants.AUDIO_PROMPT.equals(assetKind)
                        ? CloudinaryMediaService.AUDIO_TYPES.contains(contentType)
                        : MediaConstants.STUDENT_RESPONSE_AUDIO.equals(assetKind)
                                && CloudinaryMediaService.RESPONSE_AUDIO_TYPES.contains(contentType);
        if (!allowed) {
            throw new UnsupportedContentTypeException();
        }
    }

    private boolean hasPracticeBinding(CloudinaryUploadRequest request) {
        return request.practiceSessionId() != null
                || request.practiceItemId() != null
                || request.purpose() != null;
    }

    private void requirePracticeBinding(CloudinaryUploadRequest request) {
        if (practiceMediaBindingService == null
                || request.practiceSessionId() == null
                || request.practiceItemId() == null
                || !PracticeMediaConstants.RESPONSE_AUDIO_PURPOSE.equals(request.purpose())) {
            throw new UnsupportedContentTypeException();
        }
    }

    private boolean isAuthoringAssetKind(String assetKind) {
        return MediaConstants.IMAGE_PROMPT.equals(assetKind) || MediaConstants.AUDIO_PROMPT.equals(assetKind);
    }

    private boolean isPlatformAuthor(CurrentUser caller) {
        return SecurityPolicy.hasCapability(caller, SecurityCapability.ACADEMIC_DRAFT_WRITE);
    }
}
