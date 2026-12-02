package com.pte.billing.internal.controller;

import com.pte.billing.internal.dto.request.application.ApplicationQuestionMoveRequest;
import com.pte.billing.internal.dto.request.application.ApplicationQuestionRequest;
import com.pte.billing.internal.dto.response.ApplicationQuestionResponse;
import com.pte.billing.internal.service.ApplicationQuestionService;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Platform admins manage the screening questions of the public organization application. */
@RestController
@RequestMapping("/api/v1/admin/application-questions")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AdminApplicationQuestionController {

    private final ApplicationQuestionService questionService;

    public AdminApplicationQuestionController(ApplicationQuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    public ApiResponse<List<ApplicationQuestionResponse>> list() {
        return ApiResponse.success(questionService.list());
    }

    @PostMapping
    public ApiResponse<ApplicationQuestionResponse> create(@Valid @RequestBody ApplicationQuestionRequest request) {
        return ApiResponse.success(questionService.create(request, CurrentUserContext.required()));
    }

    @PutMapping("/{publicId}")
    public ApiResponse<ApplicationQuestionResponse> update(@PathVariable UUID publicId,
            @Valid @RequestBody ApplicationQuestionRequest request) {
        return ApiResponse.success(questionService.update(publicId, request, CurrentUserContext.required()));
    }

    /** Moves the question one place up or down and returns the whole list in its new order. */
    @PatchMapping("/{publicId}/position")
    public ApiResponse<List<ApplicationQuestionResponse>> move(@PathVariable UUID publicId,
            @Valid @RequestBody ApplicationQuestionMoveRequest request) {
        return ApiResponse.success(questionService.move(publicId, request.direction(), CurrentUserContext.required()));
    }

    @DeleteMapping("/{publicId}")
    public ApiResponse<Void> delete(@PathVariable UUID publicId) {
        questionService.delete(publicId, CurrentUserContext.required());
        return ApiResponse.success(null);
    }
}
