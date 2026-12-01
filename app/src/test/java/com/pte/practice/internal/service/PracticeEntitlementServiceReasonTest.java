package com.pte.practice.internal.service;

import com.pte.billing.BillingService;
import com.pte.identity.IdentityService;
import com.pte.identity.domain.User;
import com.pte.identity.domain.UserStatus;
import com.pte.practice.PracticeEntitlementReason;
import com.pte.practice.PracticeEntitlementState;
import com.pte.practice.PracticeObservability;
import com.pte.practice.internal.dto.response.PracticeEntitlementResponse;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.StudentQuota;
import com.pte.tenancy.TenancyService;
import com.pte.tenancy.TenantOrganizationSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * FR-14 / DS-04b: a locked or unavailable practice entitlement says why. {@code reason} is null while unlocked.
 */
@ExtendWith(MockitoExtension.class)
class PracticeEntitlementServiceReasonTest {

    @Mock
    private IdentityService identityService;
    @Mock
    private BillingService billingService;
    @Mock
    private TenancyService tenancyService;
    @Mock
    private PracticeObservability observability;

    private PracticeEntitlementService service;
    private UUID studentId;
    private UUID tenantId;
    private CurrentUser caller;

    @BeforeEach
    void setUp() {
        service = new PracticeEntitlementService(
                identityService, billingService, tenancyService, true, observability, com.pte.TestClocks.fixed());
        studentId = UUID.randomUUID();
        tenantId = UUID.randomUUID();
        caller = new CurrentUser(studentId, tenantId, List.of("STUDENT"));
    }

    @Test
    void reasonEnumHasExactlyTheFiveAgreedValues() {
        assertThat(EnumSet.allOf(PracticeEntitlementReason.class)).extracting(Enum::name).containsExactlyInAnyOrder(
                "ORG_SUSPENDED", "NO_SUBSCRIPTION", "QUOTA_EXCEEDED", "STUDENT_INACTIVE", "NOT_STUDENT");
    }

    @Test
    void unlockedHasNoReason() {
        activeStudentInActiveTenant();
        when(tenancyService.getStudentQuota(tenantId)).thenReturn(new StudentQuota(2, 10));
        when(billingService.hasActiveExamPackageSubscription(tenantId)).thenReturn(true);

        PracticeEntitlementResponse result = service.getEntitlement(caller, null);

        assertThat(result.practice().state()).isEqualTo(PracticeEntitlementState.UNLOCKED);
        assertThat(result.reason()).isNull();
    }

    @Test
    void suspendedOrganizationReportsOrgSuspended() {
        when(identityService.findActiveStudentInTenant(studentId, tenantId)).thenReturn(Optional.of(student()));
        when(tenancyService.findActiveTenantIds(anyCollection())).thenReturn(Set.of());

        assertThat(service.getEntitlement(caller, null).reason()).isEqualTo(PracticeEntitlementReason.ORG_SUSPENDED);
    }

    @Test
    void missingExamPackageReportsNoSubscription() {
        activeStudentInActiveTenant();
        when(tenancyService.getStudentQuota(tenantId)).thenReturn(new StudentQuota(2, 10));
        when(billingService.hasActiveExamPackageSubscription(tenantId)).thenReturn(false);

        PracticeEntitlementResponse result = service.getEntitlement(caller, null);

        assertThat(result.practice().state()).isEqualTo(PracticeEntitlementState.LOCKED);
        assertThat(result.reason()).isEqualTo(PracticeEntitlementReason.NO_SUBSCRIPTION);
    }

    @Test
    void capacityOverrunReportsQuotaExceeded() {
        activeStudentInActiveTenant();
        when(tenancyService.getStudentQuota(tenantId)).thenReturn(new StudentQuota(11, 10));

        PracticeEntitlementResponse result = service.getEntitlement(caller, null);

        assertThat(result.practice().state()).isEqualTo(PracticeEntitlementState.LOCKED);
        assertThat(result.reason()).isEqualTo(PracticeEntitlementReason.QUOTA_EXCEEDED);
    }

    @Test
    void inactiveOrRemovedStudentReportsStudentInactive() {
        when(identityService.findActiveStudentInTenant(studentId, tenantId)).thenReturn(Optional.empty());

        assertThat(service.getEntitlement(caller, null).reason()).isEqualTo(PracticeEntitlementReason.STUDENT_INACTIVE);
    }

    @Test
    void nonStudentRoleReportsNotStudent() {
        CurrentUser host = new CurrentUser(studentId, tenantId, List.of("HOST_ADMIN"));

        assertThat(service.getEntitlement(host, null).reason()).isEqualTo(PracticeEntitlementReason.NOT_STUDENT);
    }

    @Test
    void tenantlessAccountReportsNotStudent() {
        CurrentUser tenantless = new CurrentUser(studentId, null, List.of("STUDENT"));

        assertThat(service.getEntitlement(tenantless, null).reason()).isEqualTo(PracticeEntitlementReason.NOT_STUDENT);
    }

    private void activeStudentInActiveTenant() {
        when(identityService.findActiveStudentInTenant(studentId, tenantId)).thenReturn(Optional.of(student()));
        when(tenancyService.findActiveTenantIds(anyCollection())).thenReturn(Set.of(tenantId));
        lenient().when(tenancyService.findTenantOrganizationSummaries(anyCollection())).thenReturn(Map.of(
                tenantId, new TenantOrganizationSummary(tenantId, "School A", "School", false)));
    }

    private User student() {
        User user = new User();
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }
}
