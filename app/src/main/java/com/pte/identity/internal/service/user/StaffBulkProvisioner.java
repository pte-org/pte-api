package com.pte.identity.internal.service.user;

import com.pte.identity.UserCredentialsEmailRequestedEvent;
import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRequest;
import com.pte.identity.internal.dto.request.user.BulkCreateStaffRow;
import com.pte.identity.internal.dto.request.user.BulkCreateUserRow;
import com.pte.identity.internal.dto.response.BulkCreateUsersResponse;
import com.pte.identity.internal.dto.response.BulkCreateUsersResponse.CreatedUser;
import com.pte.identity.internal.dto.response.BulkCreateUsersResponse.RowError;
import com.pte.identity.internal.dto.response.RosterRowError;
import com.pte.identity.internal.exception.student.RosterValidationException;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.identity.internal.service.UserBulkCreateWriter;
import com.pte.identity.internal.service.UserProvisioningHelper;
import com.pte.identity.internal.util.UsernameGenerator;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.TenancyService;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Creates Proctor and Examiner accounts from one batch. The roster rules are the Student import rules (one
 * {@link RosterRowValidator}), plus a role that must be Proctor or Examiner; any broken row rejects the whole batch.
 * An e-mail already used in the organization is skipped. Staff never count against the Student limit, and every
 * created account must change its temporary password at first sign-in.
 */
public class StaffBulkProvisioner {

    private static final Set<Role> STAFF_ROLES = Set.of(Role.PROCTOR, Role.EXAMINER);

    private final UserRepository userRepository;
    private final UserProvisioningHelper provisioningHelper;
    private final UserBulkCreateWriter bulkCreateWriter;
    private final TenancyService tenancyService;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;
    private final RosterRowValidator rowValidator;

    public StaffBulkProvisioner(UserRepository userRepository, UserProvisioningHelper provisioningHelper,
            UserBulkCreateWriter bulkCreateWriter, TenancyService tenancyService,
            ApplicationEventPublisher eventPublisher, AuditLogService auditLogService, Clock clock) {
        this.userRepository = userRepository;
        this.provisioningHelper = provisioningHelper;
        this.bulkCreateWriter = bulkCreateWriter;
        this.tenancyService = tenancyService;
        this.eventPublisher = eventPublisher;
        this.auditLogService = auditLogService;
        this.rowValidator = new RosterRowValidator(clock);
    }

    public BulkCreateUsersResponse create(BulkCreateStaffRequest request, CurrentUser caller) {
        UUID tenantId = provisioningHelper.resolveTargetTenant(caller, request.tenantId());
        List<BulkCreateStaffRow> rows = request.rows() == null ? List.of() : request.rows();
        rejectInvalidRows(rows);
        List<String> roleNames = rows.stream().map(row -> roleOf(row).name()).distinct().toList();
        Set<Role> roles = provisioningHelper.resolveAndAuthorizeRoles(caller, roleNames);
        provisioningHelper.validateTenantScope(caller, tenantId, roles);
        Set<String> existingEmails = existingMemberEmails(tenantId, rows);
        String tenantCode = tenancyService.getTenantCode(tenantId);
        boolean sendEmail = !Boolean.FALSE.equals(request.sendCredentialsEmail());
        List<CreatedUser> created = new ArrayList<>();
        List<RowError> skipped = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            BulkCreateStaffRow row = rows.get(rowIndex);
            String email = UserAccountProvisioner.normalizeOptional(row.email());
            if (existingEmails.contains(email.toLowerCase(Locale.ROOT))) {
                skipped.add(new RowError(rowIndex, email, IdentityConstants.EMAIL_ALREADY_USED));
                continue;
            }
            Role role = roleOf(row);
            Optional<UserBulkCreateWriter.Result> result = createWithRetry(toWriterRow(row, email), tenantId,
                    tenantCode, role);
            if (result.isEmpty()) {
                skipped.add(new RowError(rowIndex, email, IdentityConstants.ROSTER_IMPORT_FAILED));
                continue;
            }
            User user = result.get().user();
            created.add(new CreatedUser(user.getPublicId(), user.getUsername(), user.getEmail(), user.getFullName(),
                    result.get().generatedPassword()));
            if (sendEmail) {
                eventPublisher.publishEvent(new UserCredentialsEmailRequestedEvent(UUID.randomUUID(),
                        user.getPublicId(), tenantId, user.getUsername(), user.getEmail(), user.getFullName(),
                        result.get().generatedPassword(), role.displayLabel(), true));
            }
        }
        if (!created.isEmpty()) {
            auditLogService.record(caller, IdentityConstants.USER_AGGREGATE, tenantId.toString(),
                    IdentityConstants.STAFF_BULK_IMPORTED,
                    IdentityConstants.STAFF_BULK_IMPORTED_SUMMARY.formatted(created.size(), skipped.size()));
        }
        return new BulkCreateUsersResponse(created, skipped);
    }

    private void rejectInvalidRows(List<BulkCreateStaffRow> rows) {
        List<RosterRowError> errors = new ArrayList<>(rowValidator.validate(rows.stream()
                .map(row -> new BulkCreateUserRow(row.email(), row.fullName(), null, null, row.phone(),
                        row.dateOfBirth()))
                .toList()));
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            if (roleOf(rows.get(rowIndex)) == null) {
                errors.add(new RosterRowError(rowIndex, IdentityConstants.ROSTER_FIELD_ROLE,
                        IdentityConstants.STAFF_ROLE_INVALID));
            }
        }
        if (!errors.isEmpty()) {
            errors.sort(Comparator.comparingInt(RosterRowError::rowIndex));
            throw new RosterValidationException(errors);
        }
    }

    /** {@code null} when the row names anything other than Proctor or Examiner. */
    private static Role roleOf(BulkCreateStaffRow row) {
        String name = UserAccountProvisioner.normalizeOptional(row.role());
        if (name == null) {
            return null;
        }
        try {
            Role role = Role.valueOf(name.toUpperCase(Locale.ROOT));
            return STAFF_ROLES.contains(role) ? role : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UserBulkCreateWriter.Row toWriterRow(BulkCreateStaffRow row, String email) {
        return new UserBulkCreateWriter.Row(email, UserAccountProvisioner.normalizeOptional(row.fullName()), null,
                null, UserAccountProvisioner.normalizeOptional(row.phone()), row.dateOfBirth());
    }

    private Set<String> existingMemberEmails(UUID tenantId, List<BulkCreateStaffRow> rows) {
        List<String> emails = rows.stream()
                .map(row -> UserAccountProvisioner.normalizeOptional(row.email()).toLowerCase(Locale.ROOT))
                .toList();
        Set<String> existing = new HashSet<>();
        userRepository.findActiveByOrganizationAndEmails(tenantId, emails).stream()
                .map(user -> UserAccountProvisioner.normalizeOptional(user.getEmail()))
                .filter(Objects::nonNull)
                .map(email -> email.toLowerCase(Locale.ROOT))
                .forEach(existing::add);
        return existing;
    }

    private Optional<UserBulkCreateWriter.Result> createWithRetry(UserBulkCreateWriter.Row row, UUID tenantId,
            String tenantCode, Role role) {
        for (int attempt = 0; attempt < UsernameGenerator.COLLISION_RETRIES; attempt++) {
            Optional<UserBulkCreateWriter.Result> result = bulkCreateWriter.createGeneratedStaff(
                    UsernameGenerator.generateUnused(tenantCode, row.email(), userRepository::existsByUsername),
                    row, tenantId, role);
            if (result.isPresent()) {
                return result;
            }
        }
        return Optional.empty();
    }
}
