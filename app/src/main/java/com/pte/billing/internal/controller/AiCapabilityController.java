package com.pte.billing.internal.controller;

import com.pte.billing.internal.dto.response.AiCapabilitiesResponse;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The AI switches as on/off flags for any signed-in user; the values themselves stay admin-only. */
@RestController
@RequestMapping("/api/v1/ai/capabilities")
public class AiCapabilityController {

    private final AiCapabilityGate aiCapabilityGate;

    public AiCapabilityController(AiCapabilityGate aiCapabilityGate) {
        this.aiCapabilityGate = aiCapabilityGate;
    }

    @GetMapping
    public ApiResponse<AiCapabilitiesResponse> capabilities() {
        return ApiResponse.success(new AiCapabilitiesResponse(
                aiCapabilityGate.isEnabled(AiCapability.QUESTION_GENERATION),
                aiCapabilityGate.isEnabled(AiCapability.EXAM_SCORING),
                aiCapabilityGate.isEnabled(AiCapability.PRACTICE_SCORING),
                aiCapabilityGate.isEnabled(AiCapability.CHAT)));
    }
}
