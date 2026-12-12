package com.pte.reporting.internal.controller;

import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.dto.ActiveSkillFormulaResponse;
import com.pte.reporting.internal.formula.dto.FormulaEvaluateRequest;
import com.pte.reporting.internal.formula.dto.FormulaEvaluateResponse;
import com.pte.reporting.internal.formula.version.SkillFormulaCalculationService;
import com.pte.reporting.internal.formula.version.SkillFormulaQueryService;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The formula in force, readable without signing in: the public "About PTE" page shows it and scores its examples
 * with it. Both paths are listed in SecurityConfig's public paths.
 */
@RestController
@RequestMapping(FormulaConstants.API_PATH + "/active")
public class ActiveSkillFormulaController {

    private final SkillFormulaQueryService queries;
    private final SkillFormulaCalculationService calculations;

    public ActiveSkillFormulaController(SkillFormulaQueryService queries,
                                        SkillFormulaCalculationService calculations) {
        this.queries = queries;
        this.calculations = calculations;
    }

    @GetMapping
    public ApiResponse<ActiveSkillFormulaResponse> active() {
        return ApiResponse.success(queries.active());
    }

    @PostMapping("/evaluate")
    public ApiResponse<FormulaEvaluateResponse> evaluate(@Valid @RequestBody FormulaEvaluateRequest request) {
        return ApiResponse.success(calculations.evaluate(request));
    }
}
