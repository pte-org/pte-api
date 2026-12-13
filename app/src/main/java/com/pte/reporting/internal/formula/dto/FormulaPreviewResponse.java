package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.internal.formula.FormulaError;

import java.util.List;

/** What saving these blocks would give; {@code expression} and the scale are {@code null} when they are invalid. */
public record FormulaPreviewResponse(
        boolean valid,
        List<FormulaError> errors,
        String expression,
        Integer scaleMin,
        Integer scaleMax) {
}
