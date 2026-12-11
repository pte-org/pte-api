package com.pte.media.dto.response;

/**
 * Public delivery links of one student photo. {@code thumbnailUrl} is a small face-centred crop for lists and
 * {@code url} a larger one for the enlarged view. Public (not {@code internal/dto}) because
 * {@link com.pte.media.MediaService} returns it to identity and session.
 */
public record StudentPhotoUrls(String thumbnailUrl, String url) {
}
