package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.internal.formula.FormulaBlock;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A version as the admin pages show it. {@code scaleMin}/{@code scaleMax} are the scores the formula gives from the
 * lowest to the highest average, {@code null} when it gives none.
 */
public record SkillFormulaVersionResponse(
        UUID publicId,
        int versionNo,
        String name,
        String status,
        List<FormulaBlock> blocks,
        String expression,
        ScoreRounding rounding,
        Integer scaleMin,
        Integer scaleMax,
        long lockVersion,
        UUID authorUserPublicId,
        String authorName,
        UUID updatedByUserPublicId,
        String updatedByName,
        UUID approverUserPublicId,
        String approverName,
        Instant submittedAt,
        Instant decidedAt,
        Instant activatedAt,
        Instant retiredAt,
        Instant createdAt,
        Instant updatedAt) {
}
