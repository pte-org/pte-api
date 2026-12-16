package com.pte.session.internal.service.audience;

import com.pte.enrollment.EnrollmentModuleService;
import com.pte.session.domain.ExamSession;
import com.pte.session.domain.ExamSessionAudienceSource;
import com.pte.session.domain.enums.AudienceSourceType;
import com.pte.session.domain.enums.SessionStatus;
import com.pte.session.internal.repository.ExamRegistrationRepository;
import com.pte.session.internal.repository.ExamSessionAudienceSourceRepository;
import com.pte.session.internal.service.SessionLifecycleService;
import com.pte.session.internal.service.enrollment.EnrollmentService;
import com.pte.shared.StartedAttemptLookup;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-15 (decision: neither {@code ClassStudent.joinedAt} nor {@code ExamSession.publishedAt} exists, so "joined after
 * publish" cannot be told apart): re-assigning a class that is ALREADY an audience source of a SCHEDULED exam is
 * rejected with 409 {@code CLASS_ALREADY_ASSIGNED} instead of silently enrolling students who joined the class since.
 * A first assignment on a SCHEDULED exam and every DRAFT behaviour stay as they are.
 *
 * <p>The older {@code SessionClassSourceServiceTest.assignAgain_enrollsNewMembersButDoesNotDuplicateTheSource}
 * encodes the behaviour this replaces and must be removed/rewritten by the implementer (contract change, not a weakening).
 */
@ExtendWith(MockitoExtension.class)
class SessionClassSourceServiceReassignTest {

    @Mock
    private SessionLifecycleService sessionLifecycleService;
    @Mock
    private EnrollmentService enrollmentService;
    @Mock
    private EnrollmentModuleService enrollmentModuleService;
    @Mock
    private ExamSessionAudienceSourceRepository sourceRepository;
    @Mock
    private ExamRegistrationRepository registrationRepository;
    @Mock
    private ExamAudienceService audienceService;
    @Mock
    private AudienceResolver resolver;
    @Mock
    private StartedAttemptLookup startedAttemptLookup;

    private SessionClassSourceService service;
    private CurrentUser hostAdmin;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID sessionPublicId = UUID.randomUUID();
    private final UUID classPublicId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new SessionClassSourceService(sessionLifecycleService, enrollmentService,
                enrollmentModuleService, sourceRepository, registrationRepository, audienceService, resolver,
                startedAttemptLookup);
        hostAdmin = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    }

    private ExamSession scheduledSession() {
        ExamSession session = new ExamSession();
        session.setId(1L);
        session.setPublicId(sessionPublicId);
        session.setTenantId(tenantId);
        session.setStatus(SessionStatus.SCHEDULED);
        when(sessionLifecycleService.findOwnedWithLock(sessionPublicId, hostAdmin)).thenReturn(session);
        return session;
    }

    @Test
    void reassigningAClassAlreadyOnAScheduledExamIsRejectedAndEnrollsNobody() {
        scheduledSession();
        when(sourceRepository.findBySessionIdAndSourceTypeAndSourcePublicId(1L, AudienceSourceType.CLASS,
                classPublicId)).thenReturn(Optional.of(new ExamSessionAudienceSource()));

        assertThatThrownBy(() -> service.assign(sessionPublicId, classPublicId, hostAdmin))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> {
                    DomainException domain = (DomainException) error;
                    assertThat(domain.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domain.getCode()).isEqualTo("CLASS_ALREADY_ASSIGNED");
                });

        verify(enrollmentService, never()).bulkEnroll(any(), any(), any());
        verify(sourceRepository, never()).save(any());
    }

    /** The class path enrolls through {@code bulkEnroll}, which refuses photo-less students; no source is recorded. */
    @Test
    void assigningAClassWithAPhotolessStudentFailsAndRecordsNoSource() {
        scheduledSession();
        when(enrollmentModuleService.findActiveStudentPublicIds(tenantId, classPublicId))
                .thenReturn(List.of(UUID.randomUUID()));
        when(sourceRepository.findBySessionIdAndSourceTypeAndSourcePublicId(1L, AudienceSourceType.CLASS,
                classPublicId)).thenReturn(Optional.empty());
        when(enrollmentService.bulkEnroll(any(), any(), any()))
                .thenThrow(new com.pte.session.internal.exception.enrollment.StudentPhotoMissingException());

        assertThatThrownBy(() -> service.assign(sessionPublicId, classPublicId, hostAdmin))
                .isInstanceOf(com.pte.session.internal.exception.enrollment.StudentPhotoMissingException.class);

        verify(sourceRepository, never()).save(any());
    }

    @Test
    void theFirstAssignmentOnAScheduledExamStillEnrollsTheClass() {
        scheduledSession();
        List<UUID> students = List.of(UUID.randomUUID());
        when(enrollmentModuleService.findActiveStudentPublicIds(tenantId, classPublicId)).thenReturn(students);
        when(sourceRepository.findBySessionIdAndSourceTypeAndSourcePublicId(1L, AudienceSourceType.CLASS,
                classPublicId)).thenReturn(Optional.empty());

        service.assign(sessionPublicId, classPublicId, hostAdmin);

        verify(enrollmentService).bulkEnroll(any(), any(), any());
        verify(sourceRepository).save(any());
    }
}
