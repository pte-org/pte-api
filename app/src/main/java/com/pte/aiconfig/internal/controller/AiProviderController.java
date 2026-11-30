package com.pte.aiconfig.internal.controller;

import com.pte.aiconfig.internal.dto.ModelListResponse;
import com.pte.aiconfig.internal.dto.ProbeResponse;
import com.pte.aiconfig.internal.dto.ProviderRequest;
import com.pte.aiconfig.internal.dto.ProviderResponse;
import com.pte.aiconfig.internal.dto.ProviderTestRequest;
import com.pte.aiconfig.internal.service.ProviderCommandService;
import com.pte.aiconfig.internal.service.ProviderQueryService;
import com.pte.aiconfig.internal.service.ProviderTestService;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The AI providers the platform admin manages. No response ever carries a key. */
@RestController
@RequestMapping("/api/v1/ai/providers")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AiProviderController {

    private final ProviderQueryService queries;
    private final ProviderCommandService commands;
    private final ProviderTestService tests;

    public AiProviderController(ProviderQueryService queries, ProviderCommandService commands,
                                ProviderTestService tests) {
        this.queries = queries;
        this.commands = commands;
        this.tests = tests;
    }

    @GetMapping
    public ApiResponse<List<ProviderResponse>> list() {
        return ApiResponse.success(queries.list());
    }

    @PostMapping
    public ApiResponse<ProviderResponse> create(@Valid @RequestBody ProviderRequest request) {
        return ApiResponse.success(commands.create(request, CurrentUserContext.required()));
    }

    @PatchMapping("/{providerId}")
    public ApiResponse<ProviderResponse> update(@PathVariable UUID providerId,
                                                @Valid @RequestBody ProviderRequest request) {
        return ApiResponse.success(commands.update(providerId, request, CurrentUserContext.required()));
    }

    @DeleteMapping("/{providerId}")
    public ApiResponse<Void> delete(@PathVariable UUID providerId) {
        commands.delete(providerId, CurrentUserContext.required());
        return ApiResponse.success(null);
    }

    @PostMapping("/test")
    public ApiResponse<ProbeResponse> test(@Valid @RequestBody ProviderTestRequest request) {
        return ApiResponse.success(tests.test(request));
    }

    @GetMapping("/{providerId}/models")
    public ApiResponse<ModelListResponse> models(@PathVariable UUID providerId) {
        return ApiResponse.success(tests.models(providerId));
    }
}
