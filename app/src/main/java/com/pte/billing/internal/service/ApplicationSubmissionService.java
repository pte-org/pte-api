package com.pte.billing.internal.service;

import com.pte.billing.internal.dto.request.application.SubmitApplicationRequest;
import com.pte.tenancy.ApplicationLocationService;
import com.pte.tenancy.ApplicationProfile;
import org.springframework.stereotype.Service;

/**
 * Entry point of the public organization application. It checks what needs outside data (the province and ward
 * against the location catalog, the answers against the active questions) <em>before</em> the write transaction
 * opens, so a slow location provider never holds a database connection, and a bad address or answer is refused
 * before anything is reserved. Deliberately not transactional: the write is {@link TenantApplicationService#submit}.
 */
@Service
public class ApplicationSubmissionService {

    private final TenantApplicationService applicationService;
    private final ApplicationAnswerService answerService;
    private final ApplicationLocationService locationService;

    public ApplicationSubmissionService(TenantApplicationService applicationService,
            ApplicationAnswerService answerService, ApplicationLocationService locationService) {
        this.applicationService = applicationService;
        this.answerService = answerService;
        this.locationService = locationService;
    }

    public void submit(SubmitApplicationRequest request) {
        ApplicationLocationService.ResolvedLocation location =
                locationService.resolve(request.provinceCode(), request.wardCode());
        ApplicationProfile profile = new ApplicationProfile(location.provinceCode(), location.provinceName(),
                location.wardCode(), location.wardName(), request.address().trim(),
                answerService.snapshot(request.answers()));
        applicationService.submit(request, profile);
    }
}
