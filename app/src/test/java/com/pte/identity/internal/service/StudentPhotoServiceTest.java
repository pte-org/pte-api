package com.pte.identity.internal.service;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.identity.internal.exception.ForbiddenUserManagementException;
import com.pte.identity.internal.exception.student.StudentPhotoInUseException;
import com.pte.identity.internal.exception.student.StudentPhotoNotForUserException;
import com.pte.shared.StudentPhotoUsagePort;
import com.pte.identity.internal.exception.UserNotFoundException;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.media.MediaService;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentPhotoServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private OrganizationMemberDirectory directory;
    @Mock
    private MediaService media;
    @Mock
    private AuditLogService audit;
    @Mock
    private StudentPhotoUsagePort usage;

    private StudentPhotoService service;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID photoId = UUID.randomUUID();
    private CurrentUser host;
    private User student;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
        service = new StudentPhotoService(users, directory, media, audit, usage);
        host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
        student = new User();
        student.setPublicId(studentId);
        student.setUsername("acme.s1");
        student.setOrganizationId(tenantId);
        student.setRoles(new HashSet<>(Set.of(Role.STUDENT)));
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }

    @Test
    void setPhoto_bindsTheValidatedPhotoAndAuditsIt() {
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.setPhoto(studentId, photoId, host);

        verify(media).validateStudentPhoto(photoId, tenantId);
        assertThat(student.getPhotoMediaPublicId()).isEqualTo(photoId);
        verify(users).saveAndFlush(student);
        verify(audit).record(host, IdentityConstants.USER_AGGREGATE, studentId.toString(),
                IdentityConstants.USER_PHOTO_SET, IdentityConstants.USER_PHOTO_SET_SUMMARY);
        commit();
        verify(media, never()).deleteStudentPhoto(any(), any());
    }

    @Test
    void setPhoto_replacingDeletesTheOldFileOnlyAfterCommit() {
        UUID oldPhoto = UUID.randomUUID();
        student.setPhotoMediaPublicId(oldPhoto);
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.setPhoto(studentId, photoId, host);

        assertThat(student.getPhotoMediaPublicId()).isEqualTo(photoId);
        verify(media, never()).deleteStudentPhoto(any(), any());
        commit();
        verify(media).deleteStudentPhoto(oldPhoto, tenantId);
    }

    @Test
    void setPhoto_aFailedDeleteNeverBreaksTheCommittedChange() {
        UUID oldPhoto = UUID.randomUUID();
        student.setPhotoMediaPublicId(oldPhoto);
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);
        doThrow(new IllegalStateException("cloudinary down")).when(media).deleteStudentPhoto(oldPhoto, tenantId);

        service.setPhoto(studentId, photoId, host);

        commit();
        assertThat(student.getPhotoMediaPublicId()).isEqualTo(photoId);
    }

    @Test
    void setPhoto_theSamePhotoAgainChangesNothing() {
        student.setPhotoMediaPublicId(photoId);
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.setPhoto(studentId, photoId, host);

        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
        commit();
        verify(media, never()).deleteStudentPhoto(any(), any());
    }

    @Test
    void setPhoto_mediaThatIsNotThisTenantsPhotoIsRejectedAndNothingIsSaved() {
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);
        doThrow(new IllegalArgumentException("not a student photo")).when(media).validateStudentPhoto(photoId, tenantId);

        assertThatThrownBy(() -> service.setPhoto(studentId, photoId, host))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(student.getPhotoMediaPublicId()).isNull();
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void setPhoto_aStudentOfAnotherOrganizationIsNotFound() {
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenThrow(new UserNotFoundException());

        assertThatThrownBy(() -> service.setPhoto(studentId, photoId, host))
                .isInstanceOf(UserNotFoundException.class);
        verifyNoInteractions(media);
    }

    @Test
    void setPhoto_anAccountThatIsNotAStudentIsRejected() {
        student.setRoles(new HashSet<>(Set.of(Role.EXAMINER)));
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        assertThatThrownBy(() -> service.setPhoto(studentId, photoId, host))
                .isInstanceOf(StudentPhotoNotForUserException.class);
        verifyNoInteractions(media);
    }

    @Test
    void onlyAHostOfAnOrganizationMaySetOrRemove() {
        CurrentUser academic = new CurrentUser(UUID.randomUUID(), tenantId, List.of("ACADEMIC_STAFF"));
        CurrentUser platformAdmin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

        for (CurrentUser caller : List.of(academic, platformAdmin)) {
            assertThatThrownBy(() -> service.setPhoto(studentId, photoId, caller))
                    .isInstanceOf(ForbiddenUserManagementException.class);
            assertThatThrownBy(() -> service.removePhoto(studentId, caller))
                    .isInstanceOf(ForbiddenUserManagementException.class);
        }
        verifyNoInteractions(directory, media);
    }

    @Test
    void removePhoto_clearsTheFieldAuditsAndDeletesTheFileAfterCommit() {
        student.setPhotoMediaPublicId(photoId);
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.removePhoto(studentId, host);

        assertThat(student.getPhotoMediaPublicId()).isNull();
        verify(audit).record(host, IdentityConstants.USER_AGGREGATE, studentId.toString(),
                IdentityConstants.USER_PHOTO_REMOVED, IdentityConstants.USER_PHOTO_REMOVED_SUMMARY);
        verify(media, never()).deleteStudentPhoto(any(), any());
        commit();
        verify(media).deleteStudentPhoto(photoId, tenantId);
    }

    @Test
    void removePhoto_isRefusedWhileTheStudentIsInAnUnfinishedExam() {
        student.setPhotoMediaPublicId(photoId);
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);
        when(usage.isInUnfinishedSession(studentId, tenantId)).thenReturn(true);

        assertThatThrownBy(() -> service.removePhoto(studentId, host))
                .isInstanceOf(StudentPhotoInUseException.class)
                .extracting(e -> ((StudentPhotoInUseException) e).getCode())
                .isEqualTo("PHOTO_IN_USE");

        assertThat(student.getPhotoMediaPublicId()).isEqualTo(photoId);
        verify(users, never()).saveAndFlush(any());
        commit();
        verifyNoInteractions(media);
    }

    @Test
    void setPhoto_replacingIsNeverGuardedByExamUsage() {
        student.setPhotoMediaPublicId(UUID.randomUUID());
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.setPhoto(studentId, photoId, host);

        assertThat(student.getPhotoMediaPublicId()).isEqualTo(photoId);
        verifyNoInteractions(usage);
    }

    @Test
    void removePhoto_whenThereIsNoneIsANoOp() {
        when(directory.requireMemberForUpdate(tenantId, studentId)).thenReturn(student);

        service.removePhoto(studentId, host);

        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
        commit();
        verifyNoInteractions(media);
    }
}
