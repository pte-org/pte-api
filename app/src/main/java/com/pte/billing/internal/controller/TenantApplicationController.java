package com.pte.billing.internal.controller;

import com.pte.billing.internal.dto.request.application.DirectOnboardRequest;
import com.pte.billing.internal.dto.request.application.RejectApplicationRequest;
import com.pte.billing.internal.dto.response.DirectOnboardResponse;
import com.pte.billing.internal.dto.request.application.SubmitApplicationRequest;
import com.pte.billing.internal.dto.response.PublicApplicationQuestionResponse;
import com.pte.billing.internal.dto.response.TenantApplicationResponse;
import com.pte.billing.internal.service.ApplicationQuestionService;
import com.pte.billing.internal.service.ApplicationSubmissionService;
import com.pte.billing.internal.service.TenantApplicationService;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import com.pte.billing.internal.dto.request.application.ApplicationStatusAction;
import com.pte.billing.internal.dto.request.application.ApplicationStatusRequest;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.exception.StatusReasonRequiredException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * {@code submit} is the one PUBLIC write endpoint in this whole codebase with
 * no JWT in front of it — see {@code SecurityConfig.PUBLIC_PATHS}, which
 * permits exactly the literal path {@code /applications} (this class maps no
 * other method there, so that doesn't accidentally open anything else).
 * The authenticated list/review endpoints are available to the explicit
 * platform operations roles; the public submit route remains unauthenticated.
 */
@RestController
@RequestMapping("/api/v1")
public class TenantApplicationController {

    private final TenantApplicationService applicationService;
    private final ApplicationSubmissionService submissionService;
    private final ApplicationQuestionService questionService;

    public TenantApplicationController(TenantApplicationService applicationService,
            ApplicationSubmissionService submissionService, ApplicationQuestionService questionService) {
        this.applicationService = applicationService;
        this.submissionService = submissionService;
        this.questionService = questionService;
    }

    @PostMapping("/applications")
    public ApiResponse<Void> submit(@Valid @RequestBody SubmitApplicationRequest request) {
        submissionService.submit(request);
        return ApiResponse.success(null);
    }

    /** The screening questions the public form shows, in display order. */
    @GetMapping("/applications/questions")
    public ApiResponse<List<PublicApplicationQuestionResponse>> questions() {
        return ApiResponse.success(questionService.listActive());
    }

    /** Platform operator creates an organization: recorded and approved at once, with its first host. */
    @PostMapping("/admin/organizations")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','PLATFORM_MANAGER')")
    public ApiResponse<DirectOnboardResponse> onboardDirect(@Valid @RequestBody DirectOnboardRequest request) {
        return ApiResponse.success(applicationService.onboardDirect(request, currentUser()));
    }

    @GetMapping("/applications")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','PLATFORM_MANAGER')")
    public ApiResponse<List<TenantApplicationResponse>> list() {
        return ApiResponse.success(applicationService.list(currentUser()));
    }

    @GetMapping("/applications/{publicId}")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','PLATFORM_MANAGER')")
    public ApiResponse<TenantApplicationResponse> get(@PathVariable UUID publicId) {
        return ApiResponse.success(applicationService.get(publicId, currentUser()));
    }

    @PatchMapping("/applications/{publicId}/status")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','PLATFORM_MANAGER')")
    public ApiResponse<TenantApplicationResponse> changeStatus(@PathVariable UUID publicId,
            @Valid @RequestBody ApplicationStatusRequest request) {
        CurrentUser caller = currentUser();
        if (request.action() == ApplicationStatusAction.APPROVE) {
            applicationService.approve(publicId, caller);
            return ApiResponse.success(null);
        }
        String reason = StatusReasonRequiredException.requireReason(request.reason(), BillingConstants.REJECT_REASON_REQUIRED);
        return ApiResponse.success(applicationService.reject(publicId, new RejectApplicationRequest(reason), caller));
    }

    private CurrentUser currentUser() {
        return CurrentUserContext.required();
    }
}
