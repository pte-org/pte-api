package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.internal.formula.FormulaBlock;
import com.pte.reporting.internal.formula.FormulaConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A draft's new content; {@code lockVersion} is the one the editor read. */
public record FormulaUpdateRequest(
        @NotBlank @Size(max = FormulaConstants.MAX_NAME_LENGTH) String name,
        @NotNull List<FormulaBlock> blocks,
        @NotNull ScoreRounding rounding,
        @NotNull Long lockVersion) {
}
