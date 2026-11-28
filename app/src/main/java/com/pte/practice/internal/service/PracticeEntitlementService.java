package com.pte.practice.internal.service;

import com.pte.billing.BillingService;
import com.pte.identity.IdentityService;
import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.practice.PracticeEntitlementGate;
import com.pte.practice.PracticeEntitlementReason;
import com.pte.practice.PracticeEntitlementState;
import com.pte.practice.PracticeObservability;
import com.pte.practice.internal.constant.PracticeConstants;
import com.pte.practice.internal.dto.response.PracticeEntitlementResponse;
import com.pte.practice.internal.exception.PracticeNotEntitledException;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.StudentQuota;
import com.pte.tenancy.TenantOrganizationSummary;
import com.pte.tenancy.TenancyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Server-authoritative practice access policy and reusable authorization seam.
 *
 * <p>Practice signs in with the roster account an organization issued (plan
 * hung-practice-password-login), so the caller's own tenant is the only
 * organization context: there is no email identity to resolve and no
 * organization to choose.
 */
@Service
public class PracticeEntitlementService implements PracticeEntitlementGate {

    private static final String UNKNOWN_STATUS = "UNKNOWN";

    private final IdentityService identityService;
    private final BillingService billingService;
    private final TenancyService tenancyService;
    private final boolean strictEntitlementEnabled;
    private final PracticeObservability observability;
    private final long refreshSeconds;
    private final Clock clock;

    PracticeEntitlementService(IdentityService identityService, BillingService billingService,
            TenancyService tenancyService, boolean strictEntitlementEnabled, PracticeObservability observability,
            Clock clock) {
        this(identityService, billingService, tenancyService, strictEntitlementEnabled, observability,
                PracticeConstants.ENTITLEMENT_REFRESH_SECONDS, clock);
    }

    /** {@code practice.entitlement.refresh-seconds}: when the practice app should ask again. */
    @Autowired
    public PracticeEntitlementService(IdentityService identityService,
            BillingService billingService, TenancyService tenancyService,
            @Value("${" + PracticeConstants.PRACTICE_STRICT_ENTITLEMENT_ENABLED_PROPERTY + ":false}")
            boolean strictEntitlementEnabled,
            PracticeObservability observability,
            @Value("${practice.entitlement.refresh-seconds:" + PracticeConstants.ENTITLEMENT_REFRESH_SECONDS + "}")
            long refreshSeconds,
            Clock clock) {
        this.refreshSeconds = refreshSeconds;
        this.identityService = identityService;
        this.billingService = billingService;
        this.tenancyService = tenancyService;
        this.strictEntitlementEnabled = strictEntitlementEnabled;
        this.observability = observability;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PracticeEntitlementResponse getEntitlement(CurrentUser caller, UUID requestedOrganizationId) {
        if (caller == null || caller.userId() == null || caller.tenantId() == null
                || !caller.hasRole(Role.STUDENT.name())) {
            return response(caller == null ? null : caller.userId(), UNKNOWN_STATUS, null, null,
                    PracticeEntitlementState.UNAVAILABLE, PracticeEntitlementReason.NOT_STUDENT);
        }
        UUID tenantId = caller.tenantId();
        Optional<User> student = identityService.findActiveStudentInTenant(caller.userId(), tenantId);
        if (student.isEmpty()) {
            return response(caller.userId(), UNKNOWN_STATUS, null, null, PracticeEntitlementState.UNAVAILABLE,
                    PracticeEntitlementReason.STUDENT_INACTIVE);
        }
        String studentStatus = student.get().getStatus().name();
        Account account = new Account(student.get().getFullName(), student.get().getEmail());
        if (!tenancyService.findActiveTenantIds(List.of(tenantId)).contains(tenantId)) {
            return response(caller.userId(), studentStatus, account, null, PracticeEntitlementState.UNAVAILABLE,
                    PracticeEntitlementReason.ORG_SUSPENDED);
        }
        TenantOrganizationSummary summary = tenancyService.findTenantOrganizationSummaries(List.of(tenantId))
                .get(tenantId);
        if (summary == null || summary.deleted()) {
            return response(caller.userId(), studentStatus, account, null, PracticeEntitlementState.UNAVAILABLE,
                    PracticeEntitlementReason.ORG_SUSPENDED);
        }
        PracticeEntitlementResponse.OrganizationContext organization =
                new PracticeEntitlementResponse.OrganizationContext(
                        tenantId, summary.name(), summary.organizationType());
        // A student account belongs to exactly one organization; asking for another one never unlocks it.
        if (requestedOrganizationId != null && !requestedOrganizationId.equals(tenantId)) {
            return response(caller.userId(), studentStatus, account, organization, PracticeEntitlementState.LOCKED,
                    null);
        }
        PracticeEntitlementState state;
        PracticeEntitlementReason reason;
        StudentQuota quota = tenancyService.getStudentQuota(tenantId);
        if (quota.current() > quota.limit()) {
            state = PracticeEntitlementState.LOCKED;
            reason = PracticeEntitlementReason.QUOTA_EXCEEDED;
        } else if (!billingService.hasActiveExamPackageSubscription(tenantId)) {
            state = PracticeEntitlementState.LOCKED;
            reason = PracticeEntitlementReason.NO_SUBSCRIPTION;
        } else {
            state = PracticeEntitlementState.UNLOCKED;
            reason = null;
        }
        return response(caller.userId(), studentStatus, account, organization, state, reason);
    }

    /** Reusable server check for session/task/media/answer mutations. */
    @Override
    @Transactional(readOnly = true)
    public void assertUnlocked(CurrentUser caller, UUID requestedOrganizationId) {
        // Rollback is fail-closed: disabling strict enforcement must not open practice mutations.
        if (!strictEntitlementEnabled || caller == null || caller.userId() == null
                || !caller.hasRole(Role.STUDENT.name())) {
            throw new PracticeNotEntitledException();
        }
        PracticeEntitlementResponse entitlement = getEntitlement(caller, requestedOrganizationId);
        if (entitlement.practice().state() != PracticeEntitlementState.UNLOCKED) {
            throw new PracticeNotEntitledException();
        }
    }

    /** Who the account belongs to, carried together so the response builder keeps a short argument list. */
    private record Account(String fullName, String email) {
    }

    private PracticeEntitlementResponse response(UUID userPublicId, String status, Account account,
            PracticeEntitlementResponse.OrganizationContext organization, PracticeEntitlementState state,
            PracticeEntitlementReason reason) {
        observability.entitlementEvaluated(state);
        return new PracticeEntitlementResponse(
                new PracticeEntitlementResponse.Student(userPublicId, status,
                        account == null ? null : account.fullName(), account == null ? null : account.email()),
                organization,
                organization == null ? List.of() : List.of(organization),
                new PracticeEntitlementResponse.PracticeStatus(state, reason),
                clock.instant().plus(refreshSeconds, ChronoUnit.SECONDS));
    }
}
