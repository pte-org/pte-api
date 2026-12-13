package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.domain.SkillFormulaVersion;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Where a version should go: PENDING (submit), ACTIVE (approve) or REJECTED. Approving also needs the ACTIVE version
 * it was compared against and the {@code lockVersion} the approver read.
 */
public record FormulaStatusRequest(
        @NotNull SkillFormulaVersion.Status target,
        UUID expectedActiveVersionPublicId,
        Long lockVersion) {
}
