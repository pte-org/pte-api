package com.pte.billing.internal.service.license;

import com.pte.billing.SubscriptionRevocationImpactQuery;
import com.pte.billing.domain.LicenseCode;
import com.pte.billing.domain.ServicePlan;
import com.pte.billing.domain.Subscription;
import com.pte.billing.domain.enums.ActivationSource;
import com.pte.billing.domain.enums.LicenseCodeStatus;
import com.pte.billing.domain.enums.PlanStatus;
import com.pte.billing.domain.enums.PlanType;
import com.pte.billing.domain.enums.SubscriptionStatus;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.dto.request.license.ConfirmLicenseRevokeRequest;
import com.pte.billing.internal.dto.response.SubscriptionActivationResponse;
import com.pte.billing.internal.dto.response.license.LicenseRevokePreviewResponse;
import com.pte.billing.internal.exception.license.LicenseCodeException;
import com.pte.billing.internal.repository.LicenseCodeRepository;
import com.pte.billing.internal.repository.ServicePlanRepository;
import com.pte.billing.internal.repository.SubscriptionRepository;
import com.pte.billing.internal.service.subscription.SubscriptionActivationService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-09 / NFR-06 (phase 07): redeeming and revoking a license code each write exactly one audit row, and only when
 * the change commits. The raw license code is a bearer secret and never appears in the audit summary.
 *
 * <p>Expected new symbols: {@code BillingConstants.AUDIT_LICENSE_REDEEM}, {@code BillingConstants.AUDIT_LICENSE_REVOKE};
 * {@code LicenseCodeRedeemer} / {@code LicenseCodeRevoker} receive the shared {@code AuditLogService} from
 * {@code LicenseCodeService} (the public constructor of {@code LicenseCodeService} does not change). Audit: five-argument
 * {@code AuditLogService.record(caller, LICENSE_CODE_AGGREGATE, licenseCodePublicId, action, summary)} with the
 * redeeming Host or revoking platform admin as caller. License issue, reveal and grant keep their existing rows.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LicenseCodeAuditTest {

    private static final String RAW_CODE = "7K4M-2Q9X-ABCD-EFGH-JKLM";

    @Mock
    private LicenseCodeRepository licenseCodeRepository;
    @Mock
    private ServicePlanRepository planRepository;
    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private LicenseCodePersistenceService licenseCodePersistenceService;
    @Mock
    private LicenseCodeGenerator licenseCodeGenerator;
    @Mock
    private SubscriptionActivationService subscriptionActivationService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private TenancyService tenancyService;

    private LicenseCodeService service;

    @BeforeEach
    void setUp() {
        service = new LicenseCodeService(licenseCodeRepository, planRepository, subscriptionRepository,
                licenseCodePersistenceService, licenseCodeGenerator, subscriptionActivationService, eventPublisher,
                auditLogService, tenancyService, com.pte.TestClocks.fixed());
    }

    private LicenseCode issuedCode() {
        LicenseCode code = LicenseCode.issue(RAW_CODE, UUID.randomUUID(), UUID.randomUUID(), com.pte.TestClocks.fixed().instant(), null);
        code.setPublicId(UUID.randomUUID());
        return code;
    }

    private ServicePlan activePlan(UUID planId) {
        ServicePlan plan = new ServicePlan();
        plan.setPublicId(planId);
        plan.setName("Exam");
        plan.setType(PlanType.EXAM_PACKAGE);
        plan.setPrice(new BigDecimal("50000.00"));
        plan.setCurrency("VND");
        plan.setDurationDays(30);
        plan.setMaxStudentsPerSession(25);
        plan.setStatus(PlanStatus.ACTIVE);
        return plan;
    }

    private CurrentUser platformAdmin() {
        return new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    }

    private CurrentUser hostAdmin(UUID tenantId) {
        return new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    }

    private void verifyNoAuditRow() {
        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void redeemWritesOneAuditRowForTheRedeemingHostWithoutTheRawCode() {
        UUID tenantId = UUID.randomUUID();
        LicenseCode code = issuedCode();
        Subscription subscription = new Subscription();
        subscription.setPublicId(UUID.randomUUID());
        SubscriptionActivationResponse activation = SubscriptionActivationResponse.fromSubscription(tenantId,
                code.getPlanId(), "PTE-EXAM-2026-ABC123", com.pte.TestClocks.fixed().instant(), com.pte.TestClocks.fixed().instant().plusSeconds(3600), 25,
                "ACTIVE", ActivationSource.LICENSE_CODE.name(), subscription.getPublicId());
        when(licenseCodeRepository.markRedeemed(eq(code.getCode()), eq(tenantId), any(),
                eq(LicenseCodeStatus.ISSUED), eq(LicenseCodeStatus.REDEEMED))).thenAnswer(call -> {
                    code.markRedeemed(tenantId, call.getArgument(2));
                    return 1;
                });
        when(licenseCodeRepository.findByCodeForUpdate(code.getCode())).thenReturn(Optional.of(code));
        when(planRepository.findByPublicIdForUpdate(code.getPlanId()))
                .thenReturn(Optional.of(activePlan(code.getPlanId())));
        when(subscriptionActivationService.activate(eq(tenantId), any(ServicePlan.class),
                eq(ActivationSource.LICENSE_CODE))).thenReturn(activation);
        when(subscriptionRepository.findByLicenseKey(activation.licenseKey())).thenReturn(Optional.of(subscription));
        when(licenseCodeRepository.saveAndFlush(code)).thenReturn(code);
        CurrentUser host = hostAdmin(tenantId);

        service.redeem(RAW_CODE, host);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(BillingConstants.LICENSE_CODE_AGGREGATE),
                eq(code.getPublicId().toString()), eq(BillingConstants.AUDIT_LICENSE_REDEEM), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain(RAW_CODE)
                .doesNotContain(RAW_CODE.replace("-", ""));
    }

    @Test
    void aCodeThatCannotBeRedeemedWritesNoAuditRow() {
        LicenseCode code = issuedCode();
        code.markRedeemed(UUID.randomUUID(), com.pte.TestClocks.fixed().instant());
        when(licenseCodeRepository.markRedeemed(any(), any(), any(), any(), any())).thenReturn(0);
        when(licenseCodeRepository.findByCode(code.getCode())).thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service.redeem(RAW_CODE, hostAdmin(UUID.randomUUID())))
                .isInstanceOf(LicenseCodeException.class);

        verifyNoAuditRow();
    }

    @Test
    void redeemWhoseActivationFailsWritesNoAuditRow() {
        UUID tenantId = UUID.randomUUID();
        LicenseCode code = issuedCode();
        when(licenseCodeRepository.markRedeemed(any(), eq(tenantId), any(), any(), any())).thenReturn(1);
        when(licenseCodeRepository.findByCodeForUpdate(code.getCode())).thenReturn(Optional.of(code));
        when(planRepository.findByPublicIdForUpdate(code.getPlanId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redeem(RAW_CODE, hostAdmin(tenantId))).isInstanceOf(RuntimeException.class);

        verifyNoAuditRow();
    }

    @Test
    void revokeWritesOneAuditRowForThePlatformAdminWithoutTheRawCode() {
        LicenseCode code = issuedCode();
        when(licenseCodeRepository.findWithLockByPublicId(code.getPublicId())).thenReturn(Optional.of(code));
        when(planRepository.findByPublicId(code.getPlanId())).thenReturn(Optional.of(activePlan(code.getPlanId())));
        when(licenseCodeRepository.saveAndFlush(code)).thenReturn(code);
        CurrentUser admin = platformAdmin();
        LicenseRevokePreviewResponse preview = service.previewRevoke(code.getPublicId(), admin);

        service.revoke(code.getPublicId(), new ConfirmLicenseRevokeRequest("manual cancellation",
                preview.scopeDigest(), preview.previewExpiresAt(), preview.effectiveState(), preview.planId(),
                null, null, false, true, true), admin);

        assertThat(code.getStatus()).isEqualTo(LicenseCodeStatus.REVOKED);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(admin), eq(BillingConstants.LICENSE_CODE_AGGREGATE),
                eq(code.getPublicId().toString()), eq(BillingConstants.AUDIT_LICENSE_REVOKE), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain(RAW_CODE)
                .doesNotContain(RAW_CODE.replace("-", ""));
    }

    @Test
    void revokeOfARedeemedCodeStillWritesOneRowAndCancelsTheSubscription() {
        UUID tenantId = UUID.randomUUID();
        UUID subscriptionId = UUID.randomUUID();
        Subscription subscription = new Subscription();
        subscription.setPublicId(subscriptionId);
        LicenseCode code = issuedCode();
        code.markRedeemed(tenantId, com.pte.TestClocks.fixed().instant());
        code.linkSubscription(subscriptionId);
        subscription.setTenantId(tenantId);
        subscription.setPlanId(code.getPlanId());
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        when(licenseCodeRepository.findWithLockByPublicId(code.getPublicId())).thenReturn(Optional.of(code));
        when(planRepository.findByPublicId(code.getPlanId())).thenReturn(Optional.of(activePlan(code.getPlanId())));
        when(subscriptionRepository.findWithLockByPublicIdAndTenantId(subscriptionId, tenantId))
                .thenReturn(Optional.of(subscription));
        when(subscriptionRepository.saveAndFlush(subscription)).thenReturn(subscription);
        when(licenseCodeRepository.saveAndFlush(code)).thenReturn(code);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof SubscriptionRevocationImpactQuery query) {
                query.respond(SubscriptionRevocationImpactQuery.SubscriptionRevocationImpact.empty(
                        subscriptionId, tenantId));
            }
            return null;
        }).when(eventPublisher).publishEvent(any(Object.class));
        CurrentUser admin = platformAdmin();
        LicenseRevokePreviewResponse preview = service.previewRevoke(code.getPublicId(), admin);

        service.revoke(code.getPublicId(), new ConfirmLicenseRevokeRequest("fraud review", preview.scopeDigest(),
                preview.previewExpiresAt(), preview.effectiveState(), preview.planId(),
                preview.subscriptionPublicId(), preview.subscriptionStatus(), true, true, true), admin);

        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        verify(auditLogService).record(eq(admin), eq(BillingConstants.LICENSE_CODE_AGGREGATE),
                eq(code.getPublicId().toString()), eq(BillingConstants.AUDIT_LICENSE_REVOKE), anyString());
    }

    @Test
    void aRevokeWithAStaleOrMissingConfirmationWritesNoAuditRow() {
        LicenseCode code = issuedCode();
        when(licenseCodeRepository.findWithLockByPublicId(code.getPublicId())).thenReturn(Optional.of(code));
        when(planRepository.findByPublicId(code.getPlanId())).thenReturn(Optional.of(activePlan(code.getPlanId())));
        CurrentUser admin = platformAdmin();

        assertThatThrownBy(() -> service.revoke(code.getPublicId(), new ConfirmLicenseRevokeRequest(
                "no preview", null, null, null, null, null, null, null, null, null), admin))
                .isInstanceOf(LicenseCodeException.class);

        assertThat(code.getStatus()).isEqualTo(LicenseCodeStatus.ISSUED);
        verifyNoAuditRow();
    }

    @Test
    void aRevokeWithoutAReasonWritesNoAuditRow() {
        CurrentUser admin = platformAdmin();

        assertThatThrownBy(() -> service.revoke(UUID.randomUUID(), new ConfirmLicenseRevokeRequest(
                " ", "digest", com.pte.TestClocks.fixed().instant(), "ISSUED", UUID.randomUUID(), null, null, false, true, true), admin))
                .isInstanceOf(LicenseCodeException.class);

        verifyNoAuditRow();
    }
}
