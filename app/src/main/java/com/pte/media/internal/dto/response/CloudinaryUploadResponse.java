package com.pte.media.internal.dto.response;

import java.util.UUID;

public record CloudinaryUploadResponse(
        UUID mediaPublicId,
        String publicId,
        String uploadUrl,
        String apiKey,
        String timestamp,
        String signature,
        String folder,
        String resourceType,
        long expiresInSeconds,
        /** Comma-separated formats the signature allows; the client must send it back unchanged. Null when unrestricted. */
        String allowedFormats) {

    public CloudinaryUploadResponse(UUID mediaPublicId, String publicId, String uploadUrl, String apiKey,
            String timestamp, String signature, String folder, String resourceType, long expiresInSeconds) {
        this(mediaPublicId, publicId, uploadUrl, apiKey, timestamp, signature, folder, resourceType,
                expiresInSeconds, null);
    }
}
