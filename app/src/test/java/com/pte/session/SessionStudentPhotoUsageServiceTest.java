package com.pte.session;

import com.pte.session.internal.repository.ExamRegistrationRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SessionStudentPhotoUsageServiceTest {

    private final ExamRegistrationRepository registrations = mock(ExamRegistrationRepository.class);
    private final SessionStudentPhotoUsageService service = new SessionStudentPhotoUsageService(registrations);

    @Test
    void delegatesToTheRepository() {
        UUID student = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        when(registrations.existsInUnfinishedSession(student, tenant)).thenReturn(true);

        assertThat(service.isInUnfinishedSession(student, tenant)).isTrue();
        assertThat(service.isInUnfinishedSession(UUID.randomUUID(), tenant)).isFalse();
    }

    @Test
    void nullArgumentsAreNeverInUse() {
        assertThat(service.isInUnfinishedSession(null, UUID.randomUUID())).isFalse();
        assertThat(service.isInUnfinishedSession(UUID.randomUUID(), null)).isFalse();
        verifyNoInteractions(registrations);
    }
}
