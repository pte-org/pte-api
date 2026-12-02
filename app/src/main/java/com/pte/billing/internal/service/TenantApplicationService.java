package com.pte.billing.internal.service;

import com.pte.billing.BillingSettingsService;
import com.pte.billing.TenantApplicationApprovedEvent;
import com.pte.billing.TenantApplicationRejectedEvent;
import com.pte.billing.TenantApplicationSubmittedEvent;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.dto.request.application.DirectOnboardRequest;
import com.pte.billing.internal.dto.request.application.RejectApplicationRequest;
import com.pte.billing.internal.dto.response.DirectOnboardResponse;
import com.pte.billing.internal.dto.request.application.SubmitApplicationRequest;
import com.pte.billing.internal.dto.response.ApplicationAnswerResponse;
import com.pte.billing.internal.dto.response.TenantApplicationResponse;
import com.pte.billing.internal.exception.application.ApplicationEmailAlreadyPendingException;
import com.pte.billing.internal.exception.application.ApplicationNotPendingException;
import com.pte.billing.internal.exception.license.RequestedCodeAlreadyUsedException;
import com.pte.billing.internal.exception.application.RequestedNameAlreadyUsedException;
import com.pte.billing.internal.exception.application.RequestedTaxCodeAlreadyUsedException;
import com.pte.billing.internal.exception.application.TenantApplicationNotFoundException;
import com.pte.billing.internal.exception.application.TenantApplicationValidationException;
import com.pte.billing.internal.mapper.TenantApplicationMapper;
import com.pte.identity.domain.HostAdminCreated;
import com.pte.identity.IdentityService;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.PlatformOperation;
import com.pte.shared.security.PlatformOperationPolicy;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.constant.SharedConstants;
import com.pte.tenancy.ApplicationLocationService;
import com.pte.tenancy.ApplicationProfile;
import com.pte.tenancy.TaxCode;
import com.pte.tenancy.TenancyService;
import com.pte.tenancy.domain.Organization;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tenant self-registration and platform review (ADR-006 §1). Depends OUT on
 * {@code tenancy} and {@code identity} only — never the other way. See
 * plan.md's module-boundary check for this phase.
 */
@Service
public class TenantApplicationService {

    private final TenancyService tenancyService;
    private final IdentityService identityService;
    private final PlatformSettingService platformSettingService;
    private final BillingSettingsService billingSettingsService;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;
    private final ApplicationAnswerService applicationAnswerService;
    private final ApplicationLocationService applicationLocationService;

    @org.springframework.beans.factory.annotation.Autowired
    public TenantApplicationService(
            TenancyService tenancyService, IdentityService identityService,
            PlatformSettingService platformSettingService, ApplicationEventPublisher eventPublisher,
            AuditLogService auditLogService, BillingSettingsService billingSettingsService,
            ApplicationAnswerService applicationAnswerService, ApplicationLocationService applicationLocationService) {
        this.applicationAnswerService = applicationAnswerService;
        this.applicationLocationService = applicationLocationService;
        this.tenancyService = tenancyService;
        this.identityService = identityService;
        this.platformSettingService = platformSettingService;
        this.eventPublisher = eventPublisher;
        this.auditLogService = auditLogService;
        this.billingSettingsService = billingSettingsService;
    }

    /**
     * Public, no auth — see class javadoc and {@code SecurityConfig.PUBLIC_PATHS}.
     */
    @Transactional
    public void submit(SubmitApplicationRequest request) {
        String organizationName = request.orgName().trim();
        if (tenancyService.existsByName(organizationName)) {
            throw new RequestedNameAlreadyUsedException();
        }
        if (tenancyService.existsByCode(request.requestedCode())) {
            throw new RequestedCodeAlreadyUsedException();
        }
        String taxCode = TaxCode.normalize(request.taxCode());
        if (tenancyService.existsByTaxCode(taxCode)) {
            throw new RequestedTaxCodeAlreadyUsedException();
        }
        if (tenancyService.hasPendingApplicationForEmail(request.contactEmail().trim())) {
            throw new ApplicationEmailAlreadyPendingException();
        }
        // Validated before anything is written: a bad address or answer must not reserve the name and code.
        ApplicationLocationService.ResolvedLocation location =
                applicationLocationService.resolve(request.provinceCode(), request.wardCode());
        ApplicationProfile profile = new ApplicationProfile(location.provinceCode(), location.provinceName(),
                location.wardCode(), location.wardName(), request.address().trim(),
                applicationAnswerService.snapshot(request.answers()));
        Organization saved;
        try {
            saved = tenancyService.submitApplication(organizationName, request.orgType(),
                    request.requestedCode(), taxCode, request.contactEmail(), request.contactPhone(), profile);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent submission slipped past the checks above; the unique indexes are the final word.
            throw translateApprovalConflict(ex);
        }
        eventPublisher.publishEvent(new TenantApplicationSubmittedEvent(
                saved.getPublicId(), saved.getName(), saved.getCode(), saved.getContactEmail()));
    }

    @Transactional(readOnly = true)
    public List<TenantApplicationResponse> list() {
        return list(null);
    }

    @Transactional(readOnly = true)
    public List<TenantApplicationResponse> list(CurrentUser caller) {
        requireOperation(caller, PlatformOperation.APPLICATION_READ, BillingConstants.AUDIT_APPLICATION_READ);
        return tenancyService.listApplications().stream()
                .map(TenantApplicationMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TenantApplicationResponse get(UUID applicationPublicId) {
        return get(applicationPublicId, null);
    }

    @Transactional(readOnly = true)
    public TenantApplicationResponse get(UUID applicationPublicId, CurrentUser caller) {
        requireOperation(caller, PlatformOperation.APPLICATION_READ, BillingConstants.AUDIT_APPLICATION_READ);
        return tenancyService.findApplication(applicationPublicId)
                .map(this::withResponseDeadline)
                .orElseThrow(TenantApplicationNotFoundException::new);
    }

    /** A pending application carries the moment its review SLA runs out; reviewed ones have no deadline. */
    private TenantApplicationResponse withResponseDeadline(Organization application) {
        List<ApplicationAnswerResponse> answers = applicationAnswerService.parse(application.getApplicationAnswers());
        if (!application.isPending() || application.getCreatedAt() == null) {
            return TenantApplicationMapper.toResponse(application, null, answers);
        }
        Instant dueAt = application.getCreatedAt()
                .plus(Duration.ofHours(billingSettingsService.getTenantApplicationResponseSlaHours()));
        return TenantApplicationMapper.toResponse(application, dueAt, answers);
    }

    /**
     * One transaction end to end: application status, the new tenant, and its
     * first HOST_ADMIN either all commit or none do. A failure creating the
     * HOST_ADMIN must not leave an orphaned tenant with no one able to log in.
     */
    @Transactional
    public void approve(UUID applicationPublicId, CurrentUser caller) {
        requireOperation(caller, PlatformOperation.APPLICATION_REVIEW, BillingConstants.AUDIT_APPLICATION_REVIEW);
        approvePending(findPendingForUpdate(applicationPublicId), caller);
    }

    /**
     * A platform operator creates an organization directly. It is recorded as an application and approved in the
     * same transaction, so it follows the approval rules exactly: the free student limit from platform settings,
     * a first HOST_ADMIN for the given email and the credentials email. Packages are granted separately.
     */
    @Transactional
    public DirectOnboardResponse onboardDirect(DirectOnboardRequest request, CurrentUser caller) {
        requireOperation(caller, PlatformOperation.TENANT_ONBOARD, BillingConstants.AUDIT_TENANT_DIRECT_ONBOARD);
        String organizationName = request.name().trim();
        if (tenancyService.existsByName(organizationName)) {
            throw new RequestedNameAlreadyUsedException();
        }
        if (tenancyService.existsByCode(request.code())) {
            throw new RequestedCodeAlreadyUsedException();
        }
        if (tenancyService.existsByTaxCode(TaxCode.normalize(request.taxCode()))) {
            throw new RequestedTaxCodeAlreadyUsedException();
        }
        Organization application = tenancyService.submitApplication(organizationName, request.organizationType(),
                request.code(), TaxCode.normalize(request.taxCode()), request.hostEmail().trim(), null);
        HostAdminCreated hostAdmin = approvePending(application, caller);
        return new DirectOnboardResponse(application.getPublicId(), application.getCode(), application.getName(),
                hostAdmin.user().getUsername());
    }

    private HostAdminCreated approvePending(Organization application, CurrentUser caller) {
        try {
            int freeStudentLimit = platformSettingService.getInteger(BillingConstants.FREE_STUDENT_LIMIT_SETTING_KEY);
            Organization tenant = tenancyService.approveApplication(application, caller.userId(), freeStudentLimit);
            HostAdminCreated hostAdmin = identityService.createHostAdmin(
                    tenant.getPublicId(), tenant.getCode(), application.getContactEmail());
            audit(caller, BillingConstants.AUDIT_APPLICATION_REVIEW, application.getPublicId(),
                    BillingConstants.AUDIT_APPLICATION_APPROVED_SUMMARY);
            eventPublisher.publishEvent(new TenantApplicationApprovedEvent(
                    application.getPublicId(), tenant.getPublicId(), application.getName(), tenant.getCode(),
                    application.getContactEmail(), hostAdmin.user().getUsername(), hostAdmin.generatedPassword()));
            return hostAdmin;
        } catch (DataIntegrityViolationException ex) {
            throw translateApprovalConflict(ex);
        }
    }

    /**
     * Rejecting frees the requested code immediately — the partial unique index
     * only covers PENDING rows.
     */
    @Transactional
    public TenantApplicationResponse reject(UUID applicationPublicId, RejectApplicationRequest request,
            CurrentUser caller) {
        requireOperation(caller, PlatformOperation.APPLICATION_REVIEW, BillingConstants.AUDIT_APPLICATION_REVIEW);
        Organization application = findPendingForUpdate(applicationPublicId);
        String reason = normalizeRejectReason(request);
        tenancyService.rejectApplication(application, caller.userId(), reason);
        audit(caller, BillingConstants.AUDIT_APPLICATION_REVIEW, application.getPublicId(),
                BillingConstants.AUDIT_APPLICATION_REJECTED_SUMMARY);
        eventPublisher.publishEvent(new TenantApplicationRejectedEvent(
                application.getPublicId(), application.getName(), application.getCode(),
                application.getContactEmail(), application.getRejectReason()));
        return TenantApplicationMapper.toResponse(application);
    }

    private Organization findPendingForUpdate(UUID applicationPublicId) {
        Organization application = tenancyService.findApplicationForUpdate(applicationPublicId)
                .orElseThrow(TenantApplicationNotFoundException::new);
        if (!application.isPending()) {
            throw new ApplicationNotPendingException();
        }
        return application;
    }

    private String normalizeRejectReason(RejectApplicationRequest request) {
        if (request == null || request.reason() == null) {
            throw new TenantApplicationValidationException(BillingConstants.REJECT_REASON_REQUIRED);
        }
        String reason = request.reason().trim();
        if (reason.isEmpty()) {
            throw new TenantApplicationValidationException(BillingConstants.REJECT_REASON_REQUIRED);
        }
        if (reason.length() > 500) {
            throw new TenantApplicationValidationException(BillingConstants.REJECT_REASON_MAX);
        }
        return reason;
    }

    private RuntimeException translateApprovalConflict(DataIntegrityViolationException ex) {
        if (containsConstraint(ex, "uq_org_code_live")) {
            return new RequestedCodeAlreadyUsedException();
        }
        if (containsConstraint(ex, "uq_org_name_live")) {
            return new RequestedNameAlreadyUsedException();
        }
        if (containsConstraint(ex, "uq_org_tax_code_live")) {
            return new RequestedTaxCodeAlreadyUsedException();
        }
        return ex;
    }

    private boolean containsConstraint(Throwable throwable, String constraint) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().contains(constraint)) {
                return true;
            }
        }
        return false;
    }

    private void requireOperation(CurrentUser caller, PlatformOperation operation, String action) {
        // Null is retained only for legacy in-process compatibility overloads;
        // HTTP controllers always resolve an authenticated platform caller.
        if (caller == null) {
            return;
        }
        if (PlatformOperationPolicy.can(caller, operation)) {
            return;
        }
        if (auditLogService != null && caller != null) {
            auditLogService.recordFailure(caller, BillingConstants.TENANT_APPLICATION_AGGREGATE, "unknown",
                    SharedConstants.AUDIT_AUTHORIZATION_DENIED, action);
        }
        throw new org.springframework.security.access.AccessDeniedException(SharedConstants.ACCESS_DENIED);
    }

    private void audit(CurrentUser caller, String action, UUID aggregateId, String summary) {
        if (auditLogService != null && caller != null) {
            auditLogService.record(caller, BillingConstants.TENANT_APPLICATION_AGGREGATE,
                    aggregateId.toString(), action, summary);
        }
    }
}
