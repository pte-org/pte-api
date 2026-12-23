package com.pte.itembank.internal.controller;

import com.pte.itembank.dto.request.BulkQuestionRequest;
import com.pte.itembank.dto.response.BulkQuestionResult;
import com.pte.itembank.internal.service.lifecycle.QuestionBulkStatusService;
import com.pte.itembank.ItembankService;
import com.pte.itembank.dto.request.CreateQuestionRequest;
import com.pte.itembank.dto.request.RejectQuestionRequest;
import com.pte.itembank.dto.request.UpdateQuestionRequest;
import com.pte.itembank.dto.response.QuestionResponse;
import com.pte.itembank.dto.response.QuestionStatsResponse;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import com.pte.shared.web.PagedResult;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import com.pte.itembank.dto.request.QuestionStatusRequest;
import com.pte.itembank.internal.constant.ItembankConstants;
import com.pte.shared.exception.StatusReasonRequiredException;
import com.pte.shared.security.SecurityRoles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.ResponseEntity;
import com.pte.itembank.internal.service.QuestionDeletionService;
import com.pte.itembank.internal.service.QuestionRevisionQuery;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/questions")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')")
public class QuestionController {

    private final ItembankService itembankService;
    private final QuestionDeletionService questionDeletionService;
    private final QuestionRevisionQuery questionRevisionQuery;
    private final QuestionBulkStatusService bulkStatusService;

    public QuestionController(ItembankService itembankService, QuestionDeletionService questionDeletionService,
            QuestionRevisionQuery questionRevisionQuery, QuestionBulkStatusService bulkStatusService) {
        this.itembankService = itembankService;
        this.questionDeletionService = questionDeletionService;
        this.questionRevisionQuery = questionRevisionQuery;
        this.bulkStatusService = bulkStatusService;
    }

    /** Sends the picked drafts, or every draft, for approval; a refused draft is skipped and reported with why. */
    @PostMapping("/submit-approval")
    public ApiResponse<BulkQuestionResult> submitApproval(@Valid @RequestBody BulkQuestionRequest request) {
        return ApiResponse.success(bulkStatusService.submitForApproval(request, currentUser()));
    }

    /** Approves the picked questions, or every one waiting; the same roles and ownership rule as one approval. */
    @PostMapping("/approve")
    public ApiResponse<BulkQuestionResult> approve(@Valid @RequestBody BulkQuestionRequest request) {
        CurrentUser caller = currentUser();
        caller.requireAnyRole(SecurityRoles.PLATFORM_ADMIN, SecurityRoles.ACADEMIC_MANAGER);
        return ApiResponse.success(bulkStatusService.approve(request, caller));
    }

    @PostMapping
    public ApiResponse<QuestionResponse> create(@Valid @RequestBody CreateQuestionRequest request) {
        return ApiResponse.success(itembankService.create(request, currentUser()));
    }

    @GetMapping("/{publicId}")
    public ApiResponse<QuestionResponse> get(@PathVariable UUID publicId) {
        return ApiResponse.success(itembankService.get(publicId, currentUser()));
    }

    /** Every revision of the question's group, newest first, so the client can compare two versions. */
    @GetMapping("/{publicId}/revisions")
    public ApiResponse<List<QuestionResponse>> revisions(@PathVariable UUID publicId) {
        return ApiResponse.success(questionRevisionQuery.revisions(publicId));
    }

    @DeleteMapping("/{publicId}")
    public ResponseEntity<Void> deleteDraft(@PathVariable UUID publicId) {
        questionDeletionService.deleteDraft(publicId, currentUser());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ApiResponse<PagedResult<QuestionResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String taskType,
            @RequestParam(required = false) String section,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String pool,
            @RequestParam(required = false) String cefrLevel,
            @RequestParam(required = false) Boolean aiGenerated) {
        return ApiResponse.success(itembankService.listAccessible(currentUser(), page, size, taskType, section, status,
                q, pool, cefrLevel, aiGenerated));
    }

    @GetMapping("/stats")
    public ApiResponse<QuestionStatsResponse> stats() {
        return ApiResponse.success(itembankService.stats(currentUser()));
    }

    @PutMapping("/{publicId}")
    public ApiResponse<QuestionResponse> update(@PathVariable UUID publicId,
            @Valid @RequestBody UpdateQuestionRequest request) {
        return ApiResponse.success(itembankService.update(publicId, request, currentUser()));
    }

    @PostMapping("/{publicId}/edit")
    public ApiResponse<QuestionResponse> createRevision(@PathVariable UUID publicId) {
        return ApiResponse.success(itembankService.createRevision(publicId, currentUser()));
    }

    @PatchMapping("/{publicId}/status")
    public ApiResponse<QuestionResponse> changeStatus(@PathVariable UUID publicId,
            @Valid @RequestBody QuestionStatusRequest request) {
        CurrentUser caller = currentUser();
        switch (request.action()) {
            case APPROVE, REJECT, PUBLISH ->
                    caller.requireAnyRole(SecurityRoles.PLATFORM_ADMIN, SecurityRoles.ACADEMIC_MANAGER);
            default -> { }
        }
        return ApiResponse.success(switch (request.action()) {
            case SUBMIT_APPROVAL -> itembankService.submitApproval(publicId, caller);
            case APPROVE -> itembankService.approve(publicId, caller);
            case REJECT -> itembankService.reject(publicId, new RejectQuestionRequest(
                    StatusReasonRequiredException.requireReason(request.reason(),
                            ItembankConstants.QUESTION_REJECTION_REASON_REQUIRED)), caller);
            case PUBLISH -> itembankService.publish(publicId, caller);
            case ARCHIVE -> itembankService.archive(publicId, caller);
            case UNARCHIVE -> itembankService.unarchive(publicId, caller);
            case WITHDRAW -> itembankService.withdraw(publicId, caller);
        });
    }

    private CurrentUser currentUser() {
        return CurrentUserContext.required();
    }
}
