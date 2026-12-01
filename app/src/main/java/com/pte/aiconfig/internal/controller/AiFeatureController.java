package com.pte.aiconfig.internal.controller;

import com.pte.aiconfig.internal.dto.FeatureBindingRequest;
import com.pte.aiconfig.internal.dto.FeatureBindingResponse;
import com.pte.aiconfig.internal.dto.TextBackupRequest;
import com.pte.aiconfig.internal.service.FeatureBindingService;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Which provider and model each AI feature uses, and the shared backup. */
@RestController
@RequestMapping("/api/v1/ai")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AiFeatureController {

    private final FeatureBindingService bindings;

    public AiFeatureController(FeatureBindingService bindings) {
        this.bindings = bindings;
    }

    @GetMapping("/features")
    public ApiResponse<List<FeatureBindingResponse>> list() {
        return ApiResponse.success(bindings.list());
    }

    @PutMapping("/features/{feature}")
    public ApiResponse<FeatureBindingResponse> bind(@PathVariable AiFeature feature,
                                                    @Valid @RequestBody FeatureBindingRequest request) {
        return ApiResponse.success(bindings.bind(feature, request, CurrentUserContext.required()));
    }

    /** Sets one backup on every bound text feature at once. */
    @PutMapping("/features/text-backup")
    public ApiResponse<List<FeatureBindingResponse>> applyTextBackup(@Valid @RequestBody TextBackupRequest request) {
        return ApiResponse.success(bindings.applyTextBackup(request, CurrentUserContext.required()));
    }
}
