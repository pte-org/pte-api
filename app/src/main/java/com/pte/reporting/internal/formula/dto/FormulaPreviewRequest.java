package com.pte.reporting.internal.formula.dto;

import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Blocks to check without saving. Missing or empty blocks are reported in the preview, not refused. */
public record FormulaPreviewRequest(List<FormulaBlock> blocks, @NotNull ScoreRounding rounding) {
}
