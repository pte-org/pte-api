package com.pte.reporting.internal.controller;

import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.reporting.internal.dto.request.ScoreSimulationRequest;
import com.pte.reporting.internal.dto.response.ScoreSimulationResponse;
import com.pte.reporting.internal.service.explain.ScoreSimulationService;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Vendor score simulator, skill and Overall step: the same roles as the item-score simulator. */
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')")
public class ScoreSimulationController {

    private final ScoreSimulationService simulations;

    public ScoreSimulationController(ScoreSimulationService simulations) {
        this.simulations = simulations;
    }

    @PostMapping(ReportingConstants.SCORE_SIMULATION_PATH)
    public ApiResponse<ScoreSimulationResponse> simulate(@Valid @RequestBody ScoreSimulationRequest request) {
        return ApiResponse.success(simulations.simulate(request));
    }
}
