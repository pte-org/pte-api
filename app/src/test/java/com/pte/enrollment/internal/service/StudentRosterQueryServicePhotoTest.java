package com.pte.enrollment.internal.service;

import com.pte.enrollment.internal.dto.response.StudentRosterRowResponse;
import com.pte.enrollment.internal.exception.InvalidStudentRosterQueryException;
import com.pte.enrollment.internal.repository.StudentRosterRepository;
import com.pte.enrollment.internal.repository.StudentRosterRow;
import com.pte.media.MediaService;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.web.PagedResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentRosterQueryServicePhotoTest {

    private final StudentRosterRepository repository = mock(StudentRosterRepository.class);
    private final MediaService media = mock(MediaService.class);
    private final StudentRosterQueryService service = new StudentRosterQueryService(repository, media);
    private final UUID tenantId = UUID.randomUUID();
    private CurrentUser host;

    @BeforeEach
    void setUp() {
        host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    }

    @Test
    void rowsCarryHasPhotoAndThumbnail_withOneMediaLookupForTheWholePage() {
        UUID photoA = UUID.randomUUID();
        UUID photoB = UUID.randomUUID();
        StudentRosterRow a = row(UUID.randomUUID(), photoA);
        StudentRosterRow b = row(UUID.randomUUID(), photoB);
        StudentRosterRow none = row(UUID.randomUUID(), null);
        when(repository.findPageForTenant(eq(tenantId), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(a, b, none), PageRequest.of(0, 20), 3));
        when(media.studentPhotoUrls(anyCollection(), eq(tenantId))).thenReturn(Map.of(
                photoA, new StudentPhotoUrls("https://cdn/a-thumb", "https://cdn/a"),
                photoB, new StudentPhotoUrls("https://cdn/b-thumb", "https://cdn/b")));

        PagedResult<StudentRosterRowResponse> result = service.search(0, 20, null, null, null, null, null, null,
                null, null, host);

        assertThat(result.data()).extracting(StudentRosterRowResponse::hasPhoto).containsExactly(true, true, false);
        assertThat(result.data()).extracting(StudentRosterRowResponse::photoThumbnailUrl)
                .containsExactly("https://cdn/a-thumb", "https://cdn/b-thumb", null);
        assertThat(result.data()).extracting(StudentRosterRowResponse::photoUrl)
                .containsExactly("https://cdn/a", "https://cdn/b", null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<UUID>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(media, times(1)).studentPhotoUrls(ids.capture(), eq(tenantId));
        assertThat(ids.getValue()).containsExactlyInAnyOrder(photoA, photoB);
    }

    @Test
    void aPhotoWhoseMediaCannotBeResolvedStillCountsAsHavingOne() {
        StudentRosterRow only = row(UUID.randomUUID(), UUID.randomUUID());
        when(repository.findPageForTenant(eq(tenantId), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(only), PageRequest.of(0, 20), 1));
        when(media.studentPhotoUrls(anyCollection(), eq(tenantId))).thenReturn(Map.of());

        PagedResult<StudentRosterRowResponse> result = service.search(0, 20, null, null, null, null, null, null,
                null, null, host);

        assertThat(result.data()).singleElement().satisfies(item -> {
            assertThat(item.hasPhoto()).isTrue();
            assertThat(item.photoThumbnailUrl()).isNull();
        });
    }

    @Test
    void photoStatusIsNormalisedAndDefaultsToAll() {
        when(repository.findPageForTenant(eq(tenantId), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.search(0, 20, null, null, null, null, null, " missing ", null, null, host);
        service.search(0, 20, null, null, null, null, null, null, null, null, host);

        ArgumentCaptor<String> photoStatus = ArgumentCaptor.forClass(String.class);
        verify(repository, times(2)).findPageForTenant(eq(tenantId), any(), any(), any(), any(), any(),
                photoStatus.capture(), any(), any(), any());
        assertThat(photoStatus.getAllValues()).containsExactly("MISSING", "ALL");
    }

    @Test
    void unknownPhotoStatusIsRejectedBeforeAnyQuery() {
        assertThatThrownBy(() -> service.search(0, 20, null, null, null, null, null, "SOMETIMES", null, null, host))
                .isInstanceOf(InvalidStudentRosterQueryException.class);
        verify(repository, never()).findPageForTenant(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any());
    }

    private static StudentRosterRow row(UUID studentId, UUID photoId) {
        StudentRosterRow row = mock(StudentRosterRow.class);
        when(row.getStudentPublicId()).thenReturn(studentId.toString());
        when(row.getPhotoMediaPublicId()).thenReturn(photoId == null ? null : photoId.toString());
        return row;
    }
}
