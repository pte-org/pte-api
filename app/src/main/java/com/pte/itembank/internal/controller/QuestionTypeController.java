package com.pte.itembank.internal.controller;

import com.pte.itembank.QuestionTypeService;
import com.pte.itembank.dto.request.CreateQuestionTypeRequest;
import com.pte.itembank.dto.request.UpdateQuestionTypeRequest;
import com.pte.itembank.dto.response.QuestionTypeResponse;
import com.pte.itembank.dto.response.SupportedQuestionTypeResponse;
import com.pte.shared.web.ApiResponse;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.security.SecurityPolicy;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Platform question-type catalog used by the question bank and admin UI. */
@RestController
@RequestMapping("/api/v1/question-types")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')")
public class QuestionTypeController {

    /** The task type lifecycle state that is still private to its author. */
    private static final String TASK_TYPE_DRAFT = "DRAFT";
    /** The task type lifecycle state in use. */
    private static final String TASK_TYPE_ACTIVE = "ACTIVE";

    private final QuestionTypeService service;

    public QuestionTypeController(QuestionTypeService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<QuestionTypeResponse>> list(
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        // The active-only list feeds pickers (composing a question for any task type in use), so it stays whole.
        if (activeOnly) {
            return ApiResponse.success(service.list(true));
        }
        CurrentUser caller = currentUser();
        return ApiResponse.success(service.list(false).stream()
                .filter(type -> isVisibleTo(caller, type.lifecycleStatus(), type.authorUserPublicId()))
                .toList());
    }

    @GetMapping("/supported")
    public ApiResponse<List<SupportedQuestionTypeResponse>> listSupported() {
        return ApiResponse.success(service.listSupported());
    }

    @GetMapping("/{publicId}")
    public ApiResponse<QuestionTypeResponse> get(@PathVariable UUID publicId) {
        return ApiResponse.success(service.get(publicId));
    }

    @PostMapping
    public ApiResponse<QuestionTypeResponse> create(
            @Valid @RequestBody CreateQuestionTypeRequest request) {
        return ApiResponse.success(service.create(request, currentUser()));
    }

    @PutMapping("/{publicId}")
    public ApiResponse<QuestionTypeResponse> update(@PathVariable UUID publicId,
                                                     @Valid @RequestBody UpdateQuestionTypeRequest request) {
        return ApiResponse.success(service.update(publicId, request, currentUser()));
    }

    @DeleteMapping("/{publicId}")
    public ApiResponse<Void> delete(@PathVariable UUID publicId) {
        service.delete(publicId, currentUser());
        return ApiResponse.success(null);
    }

    private CurrentUser currentUser() {
        return CurrentUserContext.required();
    }


    /**
     * A draft is private to its author; past it, an item is for its author and reviewers (ownerless ones for all). The
     * one in use is shared by everyone who writes questions for it, so it stays visible to all.
     */
    private static boolean isVisibleTo(CurrentUser caller, String status, UUID authorUserPublicId) {
        if (TASK_TYPE_ACTIVE.equals(status)) {
            return true;
        }
        return TASK_TYPE_DRAFT.equals(status) ? SecurityPolicy.canSeeAcademicDraft(caller, authorUserPublicId)
                : SecurityPolicy.canSeeAcademicSubmitted(caller, authorUserPublicId);
    }
}
