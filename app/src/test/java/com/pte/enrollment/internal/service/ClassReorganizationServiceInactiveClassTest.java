package com.pte.enrollment.internal.service;

import com.pte.enrollment.domain.Program;
import com.pte.enrollment.domain.TrainingClass;
import com.pte.enrollment.domain.enums.ClassStatus;
import com.pte.enrollment.internal.dto.request.MergeClassesRequest;
import com.pte.enrollment.internal.repository.ClassStudentRepository;
import com.pte.enrollment.internal.repository.ProgramRepository;
import com.pte.enrollment.internal.repository.TrainingClassRepository;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.domain.Organization;
import org.junit.jupiter.api.BeforeEach;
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

/** FR-08: merging students into a class that is not ACTIVE is rejected (409 CLASS_NOT_ACTIVE) and moves nobody. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClassReorganizationServiceInactiveClassTest {

    @Mock
    private ClassStudentRepository classStudentRepository;
    @Mock
    private TrainingClassRepository trainingClassRepository;
    @Mock
    private ProgramRepository programRepository;
    @Mock
    private AuditLogService auditLogService;

    private ClassReorganizationService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID programId = UUID.randomUUID();
    private final CurrentUser caller = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    private Program program;

    @BeforeEach
    void setUp() {
        service = new ClassReorganizationService(classStudentRepository, trainingClassRepository,
                new ClassService(trainingClassRepository, programRepository, auditLogService), auditLogService);
        Organization organization = new Organization();
        organization.setPublicId(tenantId);
        program = new Program();
        program.setPublicId(programId);
        program.setOrganization(organization);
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

    @ParameterizedTest
    @EnumSource(value = ClassStatus.class, names = {"INACTIVE", "SUSPENDED"})
    void mergeIntoANonActiveTargetIsRejectedAndMovesNobody(ClassStatus status) {
        TrainingClass target = classWith(status);
        TrainingClass source = classWith(ClassStatus.ACTIVE);

        assertThatThrownBy(() -> service.mergeClasses(tenantId, programId, target.getPublicId(),
                new MergeClassesRequest(List.of(source.getPublicId())), caller))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("CLASS_NOT_ACTIVE"));

        verify(classStudentRepository, never()).save(any());
    }
}
