package com.pte.scoring.internal.controller;

import com.pte.scoring.dto.request.ResolveGradingIssueRequest;
import com.pte.scoring.dto.response.ExaminerGradingIssueResponse;
import com.pte.scoring.dto.response.HostGradingIssueResponse;
import com.pte.scoring.internal.service.examiner.ExaminerWorkflowCommandService;
import com.pte.scoring.internal.service.examiner.issue.HostGradingIssueQueryService;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Host administration endpoints for listing and resolving examiner grading issues. */
@RestController
@RequestMapping("/api/v1/host/examiner/issues")
@PreAuthorize("hasRole('HOST_ADMIN')")
public class HostExaminerIssueController {

    private final ExaminerWorkflowCommandService workflowCommandService;
    private final HostGradingIssueQueryService issueQueryService;

    public HostExaminerIssueController(ExaminerWorkflowCommandService workflowCommandService,
            HostGradingIssueQueryService issueQueryService) {
        this.workflowCommandService = workflowCommandService;
        this.issueQueryService = issueQueryService;
    }

    /** Every grading issue of the session, oldest first, whatever its status. */
    @GetMapping
    public ApiResponse<List<HostGradingIssueResponse>> listIssues(@RequestParam UUID sessionPublicId) {
        return ApiResponse.success(issueQueryService.list(sessionPublicId, CurrentUserContext.required()));
    }

    @PostMapping("/{issuePublicId}/resolve")
    public ApiResponse<ExaminerGradingIssueResponse> resolveIssue(
            @PathVariable UUID issuePublicId,
            @Valid @RequestBody ResolveGradingIssueRequest request) {
        CurrentUser caller = CurrentUserContext.required();
        return ApiResponse.success(workflowCommandService.resolveIssue(issuePublicId, request, caller));
    }
}
