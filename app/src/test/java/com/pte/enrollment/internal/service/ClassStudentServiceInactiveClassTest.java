package com.pte.enrollment.internal.service;

import com.pte.enrollment.domain.ClassStudent;
import com.pte.enrollment.domain.Program;
import com.pte.enrollment.domain.TrainingClass;
import com.pte.enrollment.domain.enums.ClassStatus;
import com.pte.enrollment.internal.dto.request.AssignStudentRequest;
import com.pte.enrollment.internal.dto.request.BulkAssignStudentsRequest;
import com.pte.enrollment.internal.dto.request.TransferStudentRequest;
import com.pte.enrollment.internal.repository.ClassStudentRepository;
import com.pte.enrollment.internal.repository.ProgramRepository;
import com.pte.enrollment.internal.repository.TrainingClassRepository;
import com.pte.identity.IdentityService;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.domain.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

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
 * FR-08: manual placement (assign, bulkAssign, transfer) into a class that is not ACTIVE is rejected with a
 * 409 {@code CLASS_NOT_ACTIVE} DomainException and writes nothing. An ACTIVE target keeps working.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClassStudentServiceInactiveClassTest {

    private static final String CLASS_NOT_ACTIVE = "CLASS_NOT_ACTIVE";

    @Mock
    private TrainingClassRepository trainingClassRepository;
    @Mock
    private ClassStudentRepository classStudentRepository;
    @Mock
    private ProgramRepository programRepository;
    @Mock
    private IdentityService identityService;
    @Mock
    private AuditLogService auditLogService;

    private ClassStudentService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID programId = UUID.randomUUID();
    private final CurrentUser caller = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    private Program program;

    @BeforeEach
    void setUp() {
        service = new ClassStudentService(classStudentRepository, trainingClassRepository,
                new ClassService(trainingClassRepository, programRepository, auditLogService),
                identityService, auditLogService);
        Organization organization = new Organization();
        organization.setPublicId(tenantId);
        program = new Program();
        program.setPublicId(programId);
        program.setOrganization(organization);
        when(identityService.isMemberOf(any(), any())).thenReturn(true);
    }

    private TrainingClass classWith(ClassStatus status) {
        TrainingClass trainingClass = new TrainingClass();
        trainingClass.setPublicId(UUID.randomUUID());
        trainingClass.setName("Class " + status);
        trainingClass.setProgram(program);
        trainingClass.setStatus(status);
        when(trainingClassRepository.findByPublicId(trainingClass.getPublicId()))
                .thenReturn(Optional.of(trainingClass));
        return trainingClass;
    }

    private ClassStudent membershipIn(TrainingClass trainingClass) {
        ClassStudent membership = new ClassStudent();
        membership.setPublicId(UUID.randomUUID());
        membership.setTrainingClass(trainingClass);
        membership.setStudentPublicId(UUID.randomUUID());
        when(classStudentRepository.findByPublicIdAndOrganizationId(membership.getPublicId(), tenantId))
                .thenReturn(Optional.of(membership));
        return membership;
    }

    @ParameterizedTest
    @EnumSource(value = ClassStatus.class, names = {"INACTIVE", "SUSPENDED"})
    void assignIntoANonActiveClassIsRejectedAndNothingIsSaved(ClassStatus status) {
        TrainingClass target = classWith(status);

        assertThatThrownBy(() -> service.assign(tenantId, programId, target.getPublicId(),
                new AssignStudentRequest(UUID.randomUUID()), caller))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(CLASS_NOT_ACTIVE));

        verify(classStudentRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ClassStatus.class, names = {"INACTIVE", "SUSPENDED"})
    void bulkAssignIntoANonActiveClassIsRejectedAndNothingIsSaved(ClassStatus status) {
        TrainingClass target = classWith(status);

        assertThatThrownBy(() -> service.bulkAssign(tenantId, programId, target.getPublicId(),
                new BulkAssignStudentsRequest(List.of(UUID.randomUUID())), caller))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(CLASS_NOT_ACTIVE));

        verify(classStudentRepository, never()).saveAll(any());
    }

    @ParameterizedTest
    @EnumSource(value = ClassStatus.class, names = {"INACTIVE", "SUSPENDED"})
    void transferIntoANonActiveClassIsRejectedAndTheMembershipStaysPut(ClassStatus status) {
        TrainingClass source = classWith(ClassStatus.ACTIVE);
        TrainingClass target = classWith(status);
        ClassStudent membership = membershipIn(source);

        assertThatThrownBy(() -> service.transfer(tenantId, programId, source.getPublicId(),
                membership.getPublicId(), new TransferStudentRequest(target.getPublicId()), caller))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(CLASS_NOT_ACTIVE));

        assertThat(membership.getTrainingClass()).isSameAs(source);
        verify(classStudentRepository, never()).save(any());
    }

    @Test
    void transferIntoAnActiveClassStillWorks() {
        TrainingClass source = classWith(ClassStatus.ACTIVE);
        TrainingClass target = classWith(ClassStatus.ACTIVE);
        ClassStudent membership = membershipIn(source);
        when(classStudentRepository.save(membership)).thenReturn(membership);

        service.transfer(tenantId, programId, source.getPublicId(), membership.getPublicId(),
                new TransferStudentRequest(target.getPublicId()), caller);

        assertThat(membership.getTrainingClass()).isSameAs(target);
    }
}
