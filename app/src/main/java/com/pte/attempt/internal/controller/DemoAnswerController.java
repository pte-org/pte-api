package com.pte.attempt.internal.controller;

import com.pte.attempt.internal.dto.response.DemoAnswerResponse;
import com.pte.attempt.internal.service.AttemptDemoAnswerService;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Demo-only auto-fill, kept apart from the attempt lifecycle so it can be removed as a whole. */
@RestController
@RequestMapping("/api/v1/attempts")
@PreAuthorize("hasRole('STUDENT')")
public class DemoAnswerController {

    private final AttemptDemoAnswerService demoAnswerService;

    public DemoAnswerController(AttemptDemoAnswerService demoAnswerService) {
        this.demoAnswerService = demoAnswerService;
    }

    @GetMapping("/{publicId}/items/{itemPublicId}/demo-answer")
    public ApiResponse<DemoAnswerResponse> demoAnswer(@PathVariable UUID publicId, @PathVariable UUID itemPublicId) {
        return ApiResponse.success(demoAnswerService.demoAnswer(publicId, itemPublicId,
                CurrentUserContext.required()));
    }
}
