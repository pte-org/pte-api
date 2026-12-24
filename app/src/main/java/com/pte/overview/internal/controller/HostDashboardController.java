package com.pte.overview.internal.controller;

import com.pte.overview.internal.dto.response.grading.ExamGradingStatusResponse;
import com.pte.overview.internal.service.HostExamGradingService;
import java.util.List;

import com.pte.overview.internal.constant.OverviewConstants;
import com.pte.overview.internal.dto.response.HostDashboardResponse;
import com.pte.overview.internal.service.HostDashboardService;
import com.pte.shared.constant.SharedConstants;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tenant host dashboard aggregate. HOST_ADMIN only; the tenant is taken from the
 * token, so there is deliberately no tenant parameter.
 *
 * <p>The window is either a rolling {@code windowDays} preset (7, 30 or 90; default 30) or an
 * explicit {@code from}+{@code to} pair of ISO dates (inclusive, Asia/Ho_Chi_Minh, at most 366
 * days, not in the future). Mixing the two, or any malformed value, is a 400
 * {@code INVALID_DASHBOARD_WINDOW}. {@code compare} is {@code previous} (default, the equally long
 * stretch before) or {@code year} (the same days one year earlier); any other value is the same 400.
 */
@RestController
@RequestMapping(OverviewConstants.API_BASE)
@PreAuthorize("hasRole('HOST_ADMIN')")
public class HostDashboardController {

    private final HostDashboardService hostDashboardService;
    private final HostExamGradingService examGradingService;

    public HostDashboardController(HostDashboardService hostDashboardService,
            HostExamGradingService examGradingService) {
        this.hostDashboardService = hostDashboardService;
        this.examGradingService = examGradingService;
    }

    /** The host's exams that still have answers to score, results to finalise or reports to publish. */
    @GetMapping(OverviewConstants.HOST_EXAM_GRADING_PATH)
    public ApiResponse<List<ExamGradingStatusResponse>> examGrading() {
        return ApiResponse.success(examGradingService.statuses(tenantOf(CurrentUserContext.required())));
    }

    private static java.util.UUID tenantOf(CurrentUser caller) {
        if (caller.tenantId() == null) {
            throw new AccessDeniedException(SharedConstants.ACCESS_DENIED);
        }
        return caller.tenantId();
    }

    @GetMapping(OverviewConstants.HOST_PATH)
    public ApiResponse<HostDashboardResponse> host(
            @RequestParam(name = OverviewConstants.PARAM_WINDOW_DAYS, required = false) String windowDays,
            @RequestParam(name = OverviewConstants.PARAM_FROM, required = false) String from,
            @RequestParam(name = OverviewConstants.PARAM_TO, required = false) String to,
            @RequestParam(name = OverviewConstants.PARAM_COMPARE, required = false) String compare) {
        CurrentUser caller = CurrentUserContext.required();
        if (caller.tenantId() == null) {
            throw new AccessDeniedException(SharedConstants.ACCESS_DENIED);
        }
        return ApiResponse.success(hostDashboardService.build(caller.tenantId(), windowDays, from, to, compare));
    }
}
