package com.pte.identity;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.domain.UserStatus;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.media.MediaService;
import com.pte.media.dto.response.StudentPhotoUrls;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentPhotoLookupServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final MediaService media = mock(MediaService.class);
    private final StudentPhotoLookupService service = new StudentPhotoLookupService(users, media);
    private final UUID tenantId = UUID.randomUUID();

    private User account(UUID id, Role role, UUID photo) {
        User user = new User();
        user.setPublicId(id);
        user.setStatus(UserStatus.ACTIVE);
        user.setOrganizationId(tenantId);
        user.setRoles(new HashSet<>(Set.of(role)));
        user.setPhotoMediaPublicId(photo);
        return user;
    }

    @Test
    void mapsEachStudentWithAPhotoToItsLinksWithOneMediaLookup() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID noPhoto = UUID.randomUUID();
        UUID notStudent = UUID.randomUUID();
        UUID mediaA = UUID.randomUUID();
        UUID mediaB = UUID.randomUUID();
        List<UUID> asked = List.of(a, b, noPhoto, notStudent);
        when(users.findActiveByUsersAndOrganization(asked, tenantId)).thenReturn(List.of(
                account(a, Role.STUDENT, mediaA), account(b, Role.STUDENT, mediaB),
                account(noPhoto, Role.STUDENT, null), account(notStudent, Role.EXAMINER, UUID.randomUUID())));
        StudentPhotoUrls urlsA = new StudentPhotoUrls("ta", "ua");
        StudentPhotoUrls urlsB = new StudentPhotoUrls("tb", "ub");
        when(media.studentPhotoUrls(any(), org.mockito.ArgumentMatchers.eq(tenantId)))
                .thenReturn(Map.of(mediaA, urlsA, mediaB, urlsB));

        Map<UUID, StudentPhotoUrls> result = service.findPhotoUrls(tenantId, asked);

        assertThat(result).containsOnlyKeys(a, b);
        assertThat(result.get(a)).isEqualTo(urlsA);
        assertThat(result.get(b)).isEqualTo(urlsB);
        verify(media, times(1)).studentPhotoUrls(any(), any());
    }

    @Test
    void aPhotoWhoseFileIsGoneIsLeftOut() {
        UUID a = UUID.randomUUID();
        when(users.findActiveByUsersAndOrganization(List.of(a), tenantId))
                .thenReturn(List.of(account(a, Role.STUDENT, UUID.randomUUID())));
        when(media.studentPhotoUrls(any(), any())).thenReturn(Map.of());

        assertThat(service.findPhotoUrls(tenantId, List.of(a))).isEmpty();
    }

    @Test
    void oneStudentsPhotoIsReturnedEvenWhenSuspendedOrWhenItsFileIsGone() {
        UUID a = UUID.randomUUID();
        UUID photo = UUID.randomUUID();
        // A suspended account: not active, so it is absent from the batch lookup but still shown on its own page.
        User suspended = account(a, Role.STUDENT, photo);
        when(users.findActiveByUsersAndOrganization(List.of(a), tenantId)).thenReturn(List.of(suspended));
        when(media.studentPhotoUrls(any(), any()))
                .thenReturn(Map.of(photo, new StudentPhotoUrls("thumb", "full")))
                .thenReturn(Map.of());

        assertThat(service.findForStudent(tenantId, a))
                .isEqualTo(new StudentPhotoLookupService.StudentPhoto(true, "thumb", "full"));
        assertThat(service.findForStudent(tenantId, a))
                .isEqualTo(new StudentPhotoLookupService.StudentPhoto(true, null, null));
    }

    @Test
    void oneAccountThatIsNotAStudentOfTheTenantHasNoPhoto() {
        UUID a = UUID.randomUUID();
        when(users.findActiveByUsersAndOrganization(List.of(a), tenantId))
                .thenReturn(List.of(account(a, Role.EXAMINER, UUID.randomUUID())));

        assertThat(service.findForStudent(tenantId, a).hasPhoto()).isFalse();
        assertThat(service.findForStudent(null, a).hasPhoto()).isFalse();
        verify(media, never()).studentPhotoUrls(any(), any());
    }

    @Test
    void emptyInputOrNoPhotoNeverCallsMedia() {
        UUID a = UUID.randomUUID();
        when(users.findActiveByUsersAndOrganization(List.of(a), tenantId))
                .thenReturn(List.of(account(a, Role.STUDENT, null)));

        assertThat(service.findPhotoUrls(tenantId, List.of())).isEmpty();
        assertThat(service.findPhotoUrls(tenantId, null)).isEmpty();
        assertThat(service.findPhotoUrls(tenantId, List.of(a))).isEmpty();
        verify(media, never()).studentPhotoUrls(any(), any());
    }
}
