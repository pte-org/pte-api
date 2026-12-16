package com.pte.identity;

import com.pte.identity.internal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentPhotoMediaReferenceServiceTest {

    @Mock
    private UserRepository users;

    @Test
    void keepsOnlyThePhotosAnAccountStillUses() {
        UUID used = UUID.randomUUID();
        UUID free = UUID.randomUUID();
        List<UUID> asked = List.of(used, free);
        when(users.findUsedPhotoMediaIds(asked)).thenReturn(List.of(used));

        assertThat(new StudentPhotoMediaReferenceService(users).findReferencedMedia(asked)).containsExactly(used);
    }

    @Test
    void nothingAskedMeansNothingQueried() {
        StudentPhotoMediaReferenceService service = new StudentPhotoMediaReferenceService(users);

        assertThat(service.findReferencedMedia(List.of())).isEmpty();
        assertThat(service.findReferencedMedia(null)).isEmpty();
        verifyNoInteractions(users);
    }
}
