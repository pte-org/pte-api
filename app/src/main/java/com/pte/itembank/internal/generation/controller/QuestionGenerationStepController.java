package com.pte.itembank.internal.generation.controller;

import com.pte.itembank.internal.generation.dto.GenerationJobResponse;
import com.pte.itembank.internal.generation.job.StepByStepService;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Step by step on the server: turned on or off for a job or a whole batch, and Continue for a question waiting after a
 * step. Same roles as the cancel and the pause; the owner is checked in the service.
 */
@RestController
@RequestMapping("/api/v1/question-generation")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')")
public class QuestionGenerationStepController {

    /** {@code on}: stop after each step. */
    public record StepByStepRequest(@NotNull Boolean on) {
    }

    /** The question and the step it waits after (WRITTEN, REVIEWED or MEDIA). */
    public record ContinueRequest(@NotNull @Min(0) Integer index, @NotBlank String stage) {
    }

    private final StepByStepService steps;

    public QuestionGenerationStepController(StepByStepService steps) {
        this.steps = steps;
    }

    @PutMapping("/jobs/{publicId}/step-by-step")
    public ApiResponse<GenerationJobResponse> setForJob(@PathVariable UUID publicId,
                                                       @Valid @RequestBody StepByStepRequest request) {
        return ApiResponse.success(steps.setForJob(publicId, request.on(), CurrentUserContext.required()));
    }

    @PutMapping("/batches/{publicId}/step-by-step")
    public ApiResponse<Void> setForBatch(@PathVariable UUID publicId, @Valid @RequestBody StepByStepRequest request) {
        steps.setForBatch(publicId, request.on(), CurrentUserContext.required());
        return ApiResponse.success(null);
    }

    @PostMapping("/jobs/{publicId}/continue")
    public ApiResponse<GenerationJobResponse> continueJob(@PathVariable UUID publicId,
                                                         @Valid @RequestBody ContinueRequest request) {
        return ApiResponse.success(steps.continueJob(publicId, request.index(), request.stage(),
                CurrentUserContext.required()));
    }
}
