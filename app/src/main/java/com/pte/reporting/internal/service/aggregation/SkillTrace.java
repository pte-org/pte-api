package com.pte.reporting.internal.service.aggregation;

import com.pte.reporting.FormulaResult;
import com.pte.reporting.domain.enums.Skill;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How a skill's (or Overall's) score was reached. A skill lists the weighted task types, {@code totalWeight} = Σw of
 * the included ones and every Σ of the formula in {@code sums}; Overall lists the four skills' unrounded values in
 * {@code inputs}. {@code scaledScore} is the value before rounding and {@code score} the whole number; both are null
 * when there is not enough data. {@code scaleMin}/{@code scaleMax} are the formula's range with the template weights.
 *
 * <p>{@code weightedSum}, {@code ratio} and the terms' {@code contribution} describe the formula that was built into
 * the code before formulas became editable; they are filled only in snapshots published then.
 */
public record SkillTrace(List<SkillTermStep> terms, BigDecimal weightedSum, BigDecimal totalWeight, BigDecimal ratio,
                         BigDecimal scaledScore, Integer score, boolean sufficientData,
                         List<FormulaResult.Sum> sums, Map<Skill, BigDecimal> inputs, Integer scaleMin,
                         Integer scaleMax) {

    public SkillTrace {
        terms = terms == null ? List.of() : List.copyOf(terms);
        sums = sums == null ? List.of() : List.copyOf(sums);
        // A skill without enough data has a null value, so an immutable copy that rejects nulls cannot be used.
        inputs = inputs == null || inputs.isEmpty() ? Map.of() : Collections.unmodifiableMap(new EnumMap<>(inputs));
    }
}
