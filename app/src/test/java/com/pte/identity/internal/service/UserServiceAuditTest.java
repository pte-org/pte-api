package com.pte.identity.internal.service;

import com.pte.identity.UserCredentialsEmailRequestedEvent;
import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRequest;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRow;
import com.pte.identity.internal.dto.request.user.BulkCreateUserRow;
import com.pte.identity.internal.dto.request.user.BulkCreateUsersRequest;
import com.pte.identity.internal.dto.request.user.CreateUserRequest;
import com.pte.identity.internal.exception.EmailAlreadyUsedException;
import com.pte.identity.internal.exception.student.RosterValidationException;
import com.pte.identity.internal.exception.UserNotFoundException;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.shared.StartedAttemptLookup;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.TenancyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-09 / NFR-06 (phase 07): account creation, Student import, staff import and reactivation leave audit rows, and a
 * row is written only when the change commits. An import is ONE row per batch carrying counts, never one row per
 * account, and no row (single or batch) contains a generated password, a username or an e-mail address.
 *
 * <p>Expected new symbols in {@code IdentityConstants}: {@code USER_CREATED}, {@code USER_BULK_IMPORTED},
 * {@code STAFF_BULK_IMPORTED}, {@code USER_REACTIVATED} (action names) and the summary formats
 * {@code USER_BULK_IMPORTED_SUMMARY} ("... %d created ... %d skipped", created first) and
 * {@code STAFF_BULK_IMPORTED_SUMMARY} (same argument order), and {@code USER_CREATED_SUMMARY} ("%s" = role names).
 * All rows use the five-argument {@code AuditLogService.record(caller, USER_AGGREGATE, aggregateId, action, summary)};
 * the aggregate id is the new/reactivated account's public id for single actions and the tenant public id for a batch.
 * Provisioners get the {@code AuditLogService} from {@code UserService} (its constructor does not change).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceAuditTest {

    private static final String GENERATED_PASSWORD = "Abcd-2345-secret";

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
    private StartedAttemptLookup startedAttemptLookup;

    private UserService userService;
    private final UUID tenantId = UUID.randomUUID();
    private final CurrentUser host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, memberDirectory, new BCryptPasswordEncoder(),
                provisioningHelper, bulkCreateWriter, tenancyService, eventPublisher, auditLogService,
                refreshTokenService, startedAttemptLookup,
                Clock.fixed(Instant.parse("2026-11-28T03:00:00Z"), ZoneOffset.UTC));
        when(provisioningHelper.resolveTargetTenant(any(), any())).thenReturn(tenantId);
        when(tenancyService.getTenantCode(tenantId)).thenReturn("school");
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of());
    }

    private void verifyNoAuditRow() {
        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    private static UserBulkCreateWriter.Result created(String email, String username) {
        User user = new User();
        user.setPublicId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName("Person " + email);
        return new UserBulkCreateWriter.Result(user, GENERATED_PASSWORD);
    }

    private void assertNoSensitiveData(String summary, String... emails) {
        assertThat(summary).isNotBlank().doesNotContain(GENERATED_PASSWORD).doesNotContain("Abcd");
        for (String email : emails) {
            assertThat(summary).doesNotContain(email);
        }
    }

    // single create

    @Test
    void createWritesOneAuditRowForTheNewAccountWithoutItsPassword() {
        CreateUserRequest request = new CreateUserRequest("stu@tenant.example", "Student One",
                List.of("STUDENT"), null, "SC-001", "12A1", "0900000000", null);
        when(provisioningHelper.resolveAndAuthorizeRoles(host, request.roles())).thenReturn(Set.of(Role.STUDENT));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId(1L);
            user.setPublicId(UUID.randomUUID());
            return user;
        });

        userService.create(request, host);

        ArgumentCaptor<UserCredentialsEmailRequestedEvent> event =
                ArgumentCaptor.forClass(UserCredentialsEmailRequestedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(IdentityConstants.USER_AGGREGATE),
                eq(saved.getValue().getPublicId().toString()), eq(IdentityConstants.USER_CREATED), summary.capture());
        assertThat(summary.getValue()).doesNotContain(event.getValue().temporaryPassword())
                .doesNotContain("stu@tenant.example").doesNotContain(saved.getValue().getUsername());
        assertThat(summary.getValue()).contains("STUDENT");
    }

    @Test
    void createRejectedForADuplicateEmailWritesNoAuditRow() {
        CreateUserRequest request = new CreateUserRequest("dup@tenant.example", "Dup", List.of("STUDENT"), null,
                null, null, null, null);
        when(provisioningHelper.resolveAndAuthorizeRoles(host, request.roles())).thenReturn(Set.of(Role.STUDENT));
        User existing = new User();
        existing.setEmail("dup@tenant.example");
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of(existing));

        assertThatThrownBy(() -> userService.create(request, host)).isInstanceOf(EmailAlreadyUsedException.class);

        verifyNoAuditRow();
    }

    // Student import

    @Test
    void studentImportWritesOneBatchRowWithCountsAndNoPasswordsOrAddresses() {
        BulkCreateUserRow rowA = new BulkCreateUserRow("a@tenant.example", "Student A", null, null, null, null);
        BulkCreateUserRow rowB = new BulkCreateUserRow("b@tenant.example", "Student B", null, null, null, null);
        BulkCreateUserRow rowC = new BulkCreateUserRow("c@tenant.example", "Student C", null, null, null, null);
        User existingUser = new User();
        existingUser.setEmail("c@tenant.example");
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of(existingUser));
        when(bulkCreateWriter.createGeneratedStudent(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId)))
                .thenReturn(Optional.of(created("a@tenant.example", "school.a")))
                .thenReturn(Optional.of(created("b@tenant.example", "school.b")));

        userService.createBulk(new BulkCreateUsersRequest(List.of(rowA, rowB, rowC), null), host);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(IdentityConstants.USER_AGGREGATE), eq(tenantId.toString()),
                eq(IdentityConstants.USER_BULK_IMPORTED), summary.capture());
        assertThat(summary.getValue()).isEqualTo(IdentityConstants.USER_BULK_IMPORTED_SUMMARY.formatted(2, 1));
        assertNoSensitiveData(summary.getValue(), "a@tenant.example", "b@tenant.example", "c@tenant.example");
        verify(auditLogService, org.mockito.Mockito.times(1))
                .record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aRejectedStudentRosterWritesNoAuditRow() {
        BulkCreateUserRow broken = new BulkCreateUserRow(null, null, null, null, null, null);

        assertThatThrownBy(() -> userService.createBulk(new BulkCreateUsersRequest(List.of(broken), null), host))
                .isInstanceOf(RosterValidationException.class);

        verifyNoAuditRow();
    }

    // staff import

    @Test
    void staffImportWritesOneBatchRowWithCountsAndNoPasswordsOrAddresses() {
        BulkCreateStaffRow proctor = new BulkCreateStaffRow("p@school.example", "Proctor", "PROCTOR", null, null);
        BulkCreateStaffRow examiner = new BulkCreateStaffRow("e@school.example", "Examiner", "EXAMINER", null, null);
        BulkCreateStaffRow existing = new BulkCreateStaffRow("x@school.example", "Existing", "EXAMINER", null, null);
        User existingUser = new User();
        existingUser.setEmail("x@school.example");
        when(userRepository.findActiveByOrganizationAndEmails(eq(tenantId), any())).thenReturn(List.of(existingUser));
        when(bulkCreateWriter.createGeneratedStaff(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId),
                eq(Role.PROCTOR))).thenReturn(Optional.of(created("p@school.example", "school.p")));
        when(bulkCreateWriter.createGeneratedStaff(anyString(), any(UserBulkCreateWriter.Row.class), eq(tenantId),
                eq(Role.EXAMINER))).thenReturn(Optional.of(created("e@school.example", "school.e")));

        userService.createBulkStaff(new BulkCreateStaffRequest(List.of(proctor, examiner, existing), null, null),
                host);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(IdentityConstants.USER_AGGREGATE), eq(tenantId.toString()),
                eq(IdentityConstants.STAFF_BULK_IMPORTED), summary.capture());
        assertThat(summary.getValue()).isEqualTo(IdentityConstants.STAFF_BULK_IMPORTED_SUMMARY.formatted(2, 1));
        assertNoSensitiveData(summary.getValue(), "p@school.example", "e@school.example", "x@school.example");
        verify(auditLogService, org.mockito.Mockito.times(1))
                .record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aRejectedStaffBatchWritesNoAuditRow() {
        BulkCreateStaffRow wrongRole = new BulkCreateStaffRow("h@school.example", "Host", "HOST_ADMIN", null, null);

        assertThatThrownBy(() -> userService.createBulkStaff(
                new BulkCreateStaffRequest(List.of(wrongRole), null, null), host))
                .isInstanceOf(RosterValidationException.class);

        verifyNoAuditRow();
    }

    // reactivate

    private User suspendedMember(UUID publicId) {
        User user = new User();
        user.setId(5L);
        user.setPublicId(publicId);
        user.setUsername("school.exam");
        user.setEmail("exam@school.example");
        user.setFullName("Examiner");
        user.setOrganizationId(tenantId);
        user.setRoles(new HashSet<>(Set.of(Role.EXAMINER)));
        user.suspend();
        when(memberDirectory.requireMemberForUpdate(tenantId, publicId)).thenReturn(user);
        return user;
    }

    @Test
    void reactivatingASuspendedAccountWritesOneAuditRow() {
        UUID publicId = UUID.randomUUID();
        suspendedMember(publicId);

        userService.reactivate(publicId, host);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(IdentityConstants.USER_AGGREGATE), eq(publicId.toString()),
                eq(IdentityConstants.USER_REACTIVATED), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain("exam@school.example");
    }

    @Test
    void reactivatingAnAlreadyActiveAccountChangesNothingAndWritesNoAuditRow() {
        UUID publicId = UUID.randomUUID();
        User user = suspendedMember(publicId);
        user.reactivate();

        userService.reactivate(publicId, host);

        verifyNoAuditRow();
    }

    @Test
    void reactivatingAnUnknownAccountWritesNoAuditRow() {
        UUID publicId = UUID.randomUUID();
        when(memberDirectory.requireMemberForUpdate(tenantId, publicId)).thenThrow(new UserNotFoundException());

        assertThatThrownBy(() -> userService.reactivate(publicId, host)).isInstanceOf(UserNotFoundException.class);

        verifyNoAuditRow();
    }
}
