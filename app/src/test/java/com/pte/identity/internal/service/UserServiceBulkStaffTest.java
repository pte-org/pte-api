package com.pte.identity.internal.service;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRequest;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRow;
import com.pte.identity.internal.dto.response.BulkCreateUsersResponse;
import com.pte.identity.internal.dto.response.RosterRowError;
import com.pte.identity.internal.exception.student.RosterValidationException;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.TenancyService;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P2 (FR-14, F-20): {@code POST /api/v1/users/bulk-staff} creates Proctor and Examiner accounts in bulk.
 *
 * <p>Expected new symbols:
 * <ul>
 *   <li>{@code BulkCreateStaffRow(String email, String fullName, String role, String phone, LocalDate dateOfBirth)}
 *       and {@code BulkCreateStaffRequest(List<BulkCreateStaffRow> rows, UUID tenantId, Boolean sendCredentialsEmail)}
 *       in {@code identity.internal.dto.request.user};</li>
 *   <li>{@code UserService.createBulkStaff(BulkCreateStaffRequest, CurrentUser)} returning
 *       {@link BulkCreateUsersResponse};</li>
 *   <li>{@code UserBulkCreateWriter.createGeneratedStaff(String username, UserBulkCreateWriter.Row row, UUID tenantId,
 *       Role role)} returning {@code Optional<UserBulkCreateWriter.Result>} (REQUIRES_NEW, like the student writer).</li>
 * </ul>
 * Roster rules are shared with the student import: e-mail and full name required, e-mail format, e-mail unique inside
 * the file (case-insensitive) -> the whole batch is rejected with every row error. An e-mail already used in the
 * organization is skipped and reported. Only PROCTOR and EXAMINER roles are accepted (row error field "role", code
 * STAFF_ROLE_INVALID). Staff do not consume the student quota.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceBulkStaffTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationMemberDirectory memberDirectory;
    @Mock
    private UserProvisioningHelper provisioningHelper;
    @Mock
    private UserBulkCreateWriter bulkCreateWriter;
    @Mock
    private TenancyService tenancyService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private com.pte.shared.StartedAttemptLookup startedAttemptLookup;

    private UserService userService;
    private final UUID tenantId = UUID.randomUUID();
    private final CurrentUser host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, memberDirectory, new BCryptPasswordEncoder(),
                provisioningHelper, bulkCreateWriter, tenancyService, eventPublisher, auditLogService,
                refreshTokenService, startedAttemptLookup,
                Clock.fixed(Instant.parse("2026-11-09T03:00:00Z"), ZoneOffset.UTC));
        when(provisioningHelper.resolveTargetTenant(any(), any())).thenReturn(tenantId);
        when(tenancyService.getTenantCode(tenantId)).thenReturn("school");
    }

    private static BulkCreateStaffRow row(String email, String role) {
        return new BulkCreateStaffRow(email, "Staff " + email, role, null, null);
    }

    private static BulkCreateStaffRequest request(BulkCreateStaffRow... rows) {
        return new BulkCreateStaffRequest(List.of(rows), null, null);
    }

    private static UserBulkCreateWriter.Result created(String email, String username) {
        User user = new User();
        user.setPublicId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName("Staff " + email);
        return new UserBulkCreateWriter.Result(user, "Abcd-2345");
    }

    @Test
    void proctorAndExaminerRowsAreCreatedWithTheirOwnRoleAndNoStudentQuota() {
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of());
        when(bulkCreateWriter.createGeneratedStaff(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId),
                eq(Role.PROCTOR))).thenReturn(Optional.of(created("p@school.example", "school.p")));
        when(bulkCreateWriter.createGeneratedStaff(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId),
                eq(Role.EXAMINER))).thenReturn(Optional.of(created("e@school.example", "school.e")));

        BulkCreateUsersResponse response = userService.createBulkStaff(
                request(row("p@school.example", "PROCTOR"), row("e@school.example", "EXAMINER")), host);

        assertThat(response.created()).extracting(BulkCreateUsersResponse.CreatedUser::username)
                .containsExactly("school.p", "school.e");
        assertThat(response.skipped()).isEmpty();
        verify(tenancyService, never()).assertCanAddStudents(any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void anyRoleOtherThanProctorOrExaminerRejectsTheWholeBatchAndCreatesNobody() {
        BulkCreateStaffRequest request = request(row("ok@school.example", "PROCTOR"),
                row("host@school.example", "HOST_ADMIN"), row("stu@school.example", "STUDENT"),
                row("none@school.example", null));

        assertThatThrownBy(() -> userService.createBulkStaff(request, host))
                .isInstanceOfSatisfying(RosterValidationException.class, ex -> assertThat(ex.getData())
                        .asInstanceOf(InstanceOfAssertFactories.list(RosterRowError.class))
                        .extracting(RosterRowError::rowIndex, RosterRowError::field, RosterRowError::code)
                        .containsExactly(
                                tuple(1, "role", "STAFF_ROLE_INVALID"),
                                tuple(2, "role", "STAFF_ROLE_INVALID"),
                                tuple(3, "role", "STAFF_ROLE_INVALID")));

        verify(bulkCreateWriter, never()).createGeneratedStaff(anyString(), any(), any(), any());
    }

    @Test
    void missingOrRepeatedEmailsRejectTheWholeBatchWithEveryRowError() {
        BulkCreateStaffRequest request = request(row("dup@school.example", "PROCTOR"),
                row("DUP@school.example", "EXAMINER"), new BulkCreateStaffRow(null, "No Mail", "PROCTOR", null, null));

        assertThatThrownBy(() -> userService.createBulkStaff(request, host))
                .isInstanceOfSatisfying(RosterValidationException.class, ex -> assertThat(ex.getData())
                        .asInstanceOf(InstanceOfAssertFactories.list(RosterRowError.class))
                        .extracting(RosterRowError::rowIndex, RosterRowError::code)
                        .containsExactly(
                                tuple(1, IdentityConstants.DUPLICATE_EMAIL_IN_BATCH),
                                tuple(2, IdentityConstants.ROSTER_EMAIL_REQUIRED)));

        verify(bulkCreateWriter, never()).createGeneratedStaff(anyString(), any(), any(), any());
    }

    @Test
    void anEmailAlreadyUsedInTheOrganizationIsSkippedWhileTheOthersAreCreated() {
        User existing = new User();
        existing.setEmail("taken@school.example");
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of(existing));
        when(bulkCreateWriter.createGeneratedStaff(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId),
                eq(Role.EXAMINER))).thenReturn(Optional.of(created("fresh@school.example", "school.fresh")));

        BulkCreateUsersResponse response = userService.createBulkStaff(
                request(row("taken@school.example", "PROCTOR"), row("fresh@school.example", "EXAMINER")), host);

        assertThat(response.created()).extracting(BulkCreateUsersResponse.CreatedUser::email)
                .containsExactly("fresh@school.example");
        assertThat(response.skipped()).extracting(BulkCreateUsersResponse.RowError::rowIndex,
                BulkCreateUsersResponse.RowError::reason)
                .containsExactly(tuple(0, IdentityConstants.EMAIL_ALREADY_USED));
    }
}
