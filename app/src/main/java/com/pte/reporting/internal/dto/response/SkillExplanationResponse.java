package com.pte.reporting.internal.dto.response;

import com.pte.reporting.FormulaResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * A skill's (or Overall's) score with its chain: every Σ of the formula in {@code sums}, the value before rounding in
 * {@code scaledScore}, and for Overall the four skills' values in {@code inputs}. {@code weightedSum}, {@code ratio}
 * and the terms' contributions belong to the formula that used to be built into the code and are null otherwise.
 */
public record SkillExplanationResponse(
        String skill,
        Integer score,
        boolean sufficientData,
        BigDecimal weightedSum,
        BigDecimal totalWeight,
        BigDecimal ratio,
        BigDecimal scaledScore,
        List<SkillTermResponse> terms,
        List<FormulaResult.Sum> sums,
        Map<String, BigDecimal> inputs,
        Integer scaleMin,
        Integer scaleMax) {
}
