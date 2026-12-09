package com.pte.media.internal.service;

import com.pte.media.domain.MediaAsset;
import com.pte.media.domain.enums.MediaStatus;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.media.internal.constant.MediaConstants;
import com.pte.media.internal.dto.request.CloudinaryCompleteRequest;
import com.pte.media.internal.dto.request.CloudinaryUploadRequest;
import com.pte.media.internal.dto.response.CloudinaryUploadResponse;
import com.pte.media.internal.exception.MediaNotFoundException;
import com.pte.media.internal.exception.MediaNotYetUploadedException;
import com.pte.media.internal.exception.UnsupportedContentTypeException;
import com.pte.media.internal.repository.MediaAssetRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Upload, completion, links and removal of a student's reference photo. */
@ExtendWith(MockitoExtension.class)
class CloudinaryStudentPhotoTest {

    private static final String SECRET = "test-secret";
    private static final String CLOUDINARY_ID = "pte/test/student-photos/abc";
    private static final String SECURE_URL = "https://res.cloudinary.com/test-cloud/image/upload/v7/abc.jpg";

    @Mock
    private MediaAssetRepository repository;
    @Mock
    private CloudinaryAssetDestroyer destroyer;

    private final UUID tenantId = UUID.randomUUID();
    private final CurrentUser host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));

    private CloudinaryMediaService service;
    private CloudinaryUploadVerifier verifier;
    private CloudinaryStudentPhotos photos;

    @BeforeEach
    void setUp() {
        service = new CloudinaryMediaService(repository, "test-cloud", "test-key", SECRET, "pte/test", null, null,
                com.pte.TestClocks.fixed(), org.springframework.web.client.RestClient.builder());
        CloudinaryRequestSigner signer = new CloudinaryRequestSigner("test-cloud", "test-key", SECRET,
                Clock.systemUTC());
        verifier = new CloudinaryUploadVerifier(repository, signer, new MediaAccessGuard(null, null));
        photos = new CloudinaryStudentPhotos(repository, destroyer);
    }

    private CloudinaryUploadRequest photoRequest(String contentType, long bytes) {
        return new CloudinaryUploadRequest(contentType, MediaConstants.STUDENT_PHOTO, bytes);
    }

    // ---- upload request

    @Test
    void host_requestsAJpegPhotoUpload_signedWithAllowedFormatsInOwnFolder() throws Exception {
        when(repository.save(any(MediaAsset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CloudinaryUploadResponse response = service.requestUpload(photoRequest("image/jpeg",
                MediaConstants.MAX_STUDENT_PHOTO_BYTES), host);

        assertThat(response.folder()).isEqualTo("pte/test/student-photos");
        assertThat(response.resourceType()).isEqualTo("image");
        assertThat(response.uploadUrl()).endsWith("/image/upload");
        assertThat(response.allowedFormats()).isEqualTo("jpg,png");
        String payload = "allowed_formats=jpg,png&folder=pte/test/student-photos&public_id="
                + response.mediaPublicId() + "&timestamp=" + response.timestamp();
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1")
                .digest((payload + SECRET).getBytes(StandardCharsets.UTF_8)));
        assertThat(response.signature()).isEqualTo(expected);

        ArgumentCaptor<MediaAsset> captor = ArgumentCaptor.forClass(MediaAsset.class);
        verify(repository).save(captor.capture());
        MediaAsset media = captor.getValue();
        assertThat(media.getTenantId()).isEqualTo(tenantId);
        assertThat(media.getPurpose()).isEqualTo(MediaConstants.STUDENT_PHOTO_PURPOSE);
        assertThat(media.getCloudinaryResourceType()).isEqualTo("image");
    }

    @Test
    void host_requestsAPngPhotoUpload() {
        when(repository.save(any(MediaAsset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThatCode(() -> service.requestUpload(photoRequest("image/png", 1024L), host)).doesNotThrowAnyException();
    }

    @Test
    void photoLargerThanFiveMegabytes_isRejected() {
        assertThatThrownBy(() -> service.requestUpload(
                photoRequest("image/jpeg", MediaConstants.MAX_STUDENT_PHOTO_BYTES + 1), host))
                .isInstanceOf(UnsupportedContentTypeException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void gifAndPdf_areRejected() {
        assertThatThrownBy(() -> service.requestUpload(photoRequest("image/gif", 1024L), host))
                .isInstanceOf(UnsupportedContentTypeException.class);
        assertThatThrownBy(() -> service.requestUpload(photoRequest("application/pdf", 1024L), host))
                .isInstanceOf(UnsupportedContentTypeException.class);
    }

    @Test
    void nonHostAndTenantlessCallers_areDenied() {
        CurrentUser academic = new CurrentUser(UUID.randomUUID(), tenantId, List.of("ACADEMIC_STAFF"));
        CurrentUser platformAdmin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
        CurrentUser student = new CurrentUser(UUID.randomUUID(), tenantId, List.of("STUDENT"));

        for (CurrentUser caller : List.of(academic, platformAdmin, student)) {
            assertThatThrownBy(() -> service.requestUpload(photoRequest("image/jpeg", 1024L), caller))
                    .isInstanceOf(AccessDeniedException.class);
        }
        verify(repository, never()).save(any());
    }

    // ---- completion

    private MediaAsset pendingPhoto() {
        MediaAsset media = new MediaAsset();
        media.setPublicId(UUID.randomUUID());
        media.setTenantId(tenantId);
        media.setOwnerPublicId(host.userId());
        media.setContentType("image/jpeg");
        media.setCloudinaryPublicId(CLOUDINARY_ID);
        media.setCloudinaryResourceType("image");
        media.setSizeBytes(5_000L);
        media.setPurpose(MediaConstants.STUDENT_PHOTO_PURPOSE);
        return media;
    }

    private CloudinaryCompleteRequest complete(String format) throws Exception {
        String payload = "public_id=" + CLOUDINARY_ID + "&version=7" + SECRET;
        String signature = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1")
                .digest(payload.getBytes(StandardCharsets.UTF_8)));
        return new CloudinaryCompleteRequest(CLOUDINARY_ID, "asset-1", SECURE_URL, "image", format, 4_000L, null, 7L,
                signature);
    }

    @Test
    void completingAPhotoUploadInAnotherFormat_isRejected() throws Exception {
        MediaAsset media = pendingPhoto();
        when(repository.findByPublicId(media.getPublicId())).thenReturn(Optional.of(media));

        assertThatThrownBy(() -> verifier.completeUpload(media.getPublicId(), complete("gif"), host))
                .isInstanceOf(UnsupportedContentTypeException.class);
        assertThat(media.getStatus()).isNotEqualTo(MediaStatus.UPLOADED);
    }

    @Test
    void completingAJpgOrPngUpload_marksItUploaded() throws Exception {
        MediaAsset jpg = pendingPhoto();
        when(repository.findByPublicId(jpg.getPublicId())).thenReturn(Optional.of(jpg));
        MediaAsset png = pendingPhoto();
        when(repository.findByPublicId(png.getPublicId())).thenReturn(Optional.of(png));

        verifier.completeUpload(jpg.getPublicId(), complete("jpg"), host);
        verifier.completeUpload(png.getPublicId(), complete("PNG"), host);

        assertThat(jpg.getStatus()).isEqualTo(MediaStatus.UPLOADED);
        assertThat(png.getStatus()).isEqualTo(MediaStatus.UPLOADED);
    }

    // ---- validate

    private MediaAsset finishedPhoto() {
        MediaAsset media = pendingPhoto();
        media.setSecureUrl(SECURE_URL);
        media.markUploaded();
        return media;
    }

    @Test
    void validate_acceptsAFinishedPhotoOfTheTenant() {
        MediaAsset media = finishedPhoto();
        when(repository.findByPublicIdAndTenantId(media.getPublicId(), tenantId)).thenReturn(Optional.of(media));

        assertThatCode(() -> photos.validate(media.getPublicId(), tenantId)).doesNotThrowAnyException();
    }

    @Test
    void validate_rejectsMediaOfAnotherTenantOrAnotherKind() {
        UUID elsewhere = UUID.randomUUID();
        when(repository.findByPublicIdAndTenantId(elsewhere, tenantId)).thenReturn(Optional.empty());
        MediaAsset image = finishedPhoto();
        image.setPurpose(null);
        when(repository.findByPublicIdAndTenantId(image.getPublicId(), tenantId)).thenReturn(Optional.of(image));

        assertThatThrownBy(() -> photos.validate(elsewhere, tenantId)).isInstanceOf(MediaNotFoundException.class);
        assertThatThrownBy(() -> photos.validate(image.getPublicId(), tenantId))
                .isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void validate_rejectsAnUploadThatIsNotFinished() {
        MediaAsset media = pendingPhoto();
        when(repository.findByPublicIdAndTenantId(media.getPublicId(), tenantId)).thenReturn(Optional.of(media));

        assertThatThrownBy(() -> photos.validate(media.getPublicId(), tenantId))
                .isInstanceOf(MediaNotYetUploadedException.class);
    }

    // ---- links

    @Test
    void urls_buildsAFaceCroppedThumbnailAndALargeLink() {
        MediaAsset media = finishedPhoto();
        when(repository.findAllForTrustedTenant(List.of(media.getPublicId()), tenantId))
                .thenReturn(List.of(media));

        Map<UUID, StudentPhotoUrls> urls = photos.urls(List.of(media.getPublicId()), tenantId);

        assertThat(urls.get(media.getPublicId()).thumbnailUrl()).isEqualTo(
                "https://res.cloudinary.com/test-cloud/image/upload/c_fill,g_face,w_96,h_96,f_auto,q_auto/v7/abc.jpg");
        assertThat(urls.get(media.getPublicId()).url()).isEqualTo(
                "https://res.cloudinary.com/test-cloud/image/upload/c_limit,w_600,f_auto,q_auto/v7/abc.jpg");
    }

    @Test
    void urls_leavesOutUnfinishedAndNonPhotoMedia() {
        MediaAsset pending = pendingPhoto();
        MediaAsset other = finishedPhoto();
        other.setPurpose(null);
        List<UUID> ids = List.of(pending.getPublicId(), other.getPublicId());
        when(repository.findAllForTrustedTenant(ids, tenantId)).thenReturn(List.of(pending, other));

        assertThat(photos.urls(ids, tenantId)).isEmpty();
        assertThat(photos.urls(List.of(), tenantId)).isEmpty();
    }

    // ---- delete

    @Test
    void delete_removesTheFileAndItsRow() {
        MediaAsset media = finishedPhoto();
        when(repository.findByPublicIdAndTenantId(media.getPublicId(), tenantId)).thenReturn(Optional.of(media));
        when(destroyer.destroy(media)).thenReturn(true);

        photos.delete(media.getPublicId(), tenantId);

        verify(repository).delete(media);
    }

    @Test
    void delete_keepsTheRowWhenCloudinaryFails_andNeverThrows() {
        MediaAsset media = finishedPhoto();
        when(repository.findByPublicIdAndTenantId(media.getPublicId(), tenantId)).thenReturn(Optional.of(media));
        when(destroyer.destroy(media)).thenThrow(new IllegalStateException("cloudinary down"));

        assertThatCode(() -> photos.delete(media.getPublicId(), tenantId)).doesNotThrowAnyException();
        verify(repository, never()).delete(any(MediaAsset.class));
    }

    @Test
    void delete_ignoresMediaThatIsNotAStudentPhoto() {
        MediaAsset media = finishedPhoto();
        media.setPurpose(null);
        when(repository.findByPublicIdAndTenantId(media.getPublicId(), tenantId)).thenReturn(Optional.of(media));

        photos.delete(media.getPublicId(), tenantId);

        verify(destroyer, never()).destroy(any());
        verify(repository, never()).delete(any(MediaAsset.class));
    }
}
