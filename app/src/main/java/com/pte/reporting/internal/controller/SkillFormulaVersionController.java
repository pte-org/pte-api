package com.pte.reporting.internal.controller;

import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.dto.FormulaCreateRequest;
import com.pte.reporting.internal.formula.dto.FormulaPreviewRequest;
import com.pte.reporting.internal.formula.dto.FormulaPreviewResponse;
import com.pte.reporting.internal.formula.dto.FormulaStatusRequest;
import com.pte.reporting.internal.formula.dto.FormulaUpdateRequest;
import com.pte.reporting.internal.formula.dto.SkillFormulaVersionResponse;
import com.pte.reporting.internal.formula.version.SkillFormulaApprovalService;
import com.pte.reporting.internal.formula.version.SkillFormulaCalculationService;
import com.pte.reporting.internal.formula.version.SkillFormulaDraftService;
import com.pte.reporting.internal.formula.version.SkillFormulaException;
import com.pte.reporting.internal.formula.version.SkillFormulaQueryService;
import com.pte.reporting.internal.formula.version.SkillFormulaResponseMapper;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Vendor API of the skill score formula. Every academic role writes drafts; approving and rejecting are limited
 * further by the approval service.
 */
@RestController
@RequestMapping(FormulaConstants.API_PATH)
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')")
public class SkillFormulaVersionController {

    private final SkillFormulaQueryService queries;
    private final SkillFormulaDraftService drafts;
    private final SkillFormulaApprovalService approvals;
    private final SkillFormulaCalculationService calculations;
    private final SkillFormulaResponseMapper mapper;

    public SkillFormulaVersionController(SkillFormulaQueryService queries, SkillFormulaDraftService drafts,
                                         SkillFormulaApprovalService approvals,
                                         SkillFormulaCalculationService calculations,
                                         SkillFormulaResponseMapper mapper) {
        this.queries = queries;
        this.drafts = drafts;
        this.approvals = approvals;
        this.calculations = calculations;
        this.mapper = mapper;
    }

    @GetMapping
    public ApiResponse<List<SkillFormulaVersionResponse>> list(
            @RequestParam(name = "status", required = false) SkillFormulaVersion.Status status,
            @RequestParam(name = "versionNo", required = false) Integer versionNo) {
        return ApiResponse.success(queries.list(status, versionNo));
    }

    @GetMapping("/{publicId}")
    public ApiResponse<SkillFormulaVersionResponse> get(@PathVariable UUID publicId) {
        return ApiResponse.success(queries.get(publicId));
    }

    @PostMapping
    public ApiResponse<SkillFormulaVersionResponse> create(@Valid @RequestBody FormulaCreateRequest request) {
        return ApiResponse.success(mapper.toResponse(drafts.createDraft(request, CurrentUserContext.required())));
    }

    @PutMapping("/{publicId}")
    public ApiResponse<SkillFormulaVersionResponse> update(@PathVariable UUID publicId,
                                                           @Valid @RequestBody FormulaUpdateRequest request) {
        return ApiResponse.success(mapper.toResponse(
                drafts.updateDraft(publicId, request, CurrentUserContext.required())));
    }

    @DeleteMapping("/{publicId}")
    public ApiResponse<Void> discard(@PathVariable UUID publicId) {
        drafts.discard(publicId, CurrentUserContext.required());
        return ApiResponse.success(null);
    }

    @PatchMapping("/{publicId}/status")
    public ApiResponse<SkillFormulaVersionResponse> status(@PathVariable UUID publicId,
                                                           @Valid @RequestBody FormulaStatusRequest request) {
        CurrentUser caller = CurrentUserContext.required();
        SkillFormulaVersion version = switch (request.target()) {
            case PENDING -> approvals.submit(publicId, caller);
            case ACTIVE -> approvals.activate(publicId, request.expectedActiveVersionPublicId(),
                    request.lockVersion(), caller);
            case REJECTED -> approvals.reject(publicId, caller);
            case DRAFT, RETIRED -> throw new SkillFormulaException(HttpStatus.CONFLICT,
                    FormulaConstants.VERSION_STATUS_INVALID);
        };
        return ApiResponse.success(mapper.toResponse(version));
    }

    @PostMapping("/preview")
    public ApiResponse<FormulaPreviewResponse> preview(@Valid @RequestBody FormulaPreviewRequest request) {
        return ApiResponse.success(calculations.preview(request.blocks(), request.rounding()));
    }
}
