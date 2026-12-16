package com.pte.reporting;

import java.math.BigDecimal;
import java.util.List;

/**
 * A score and how it was reached. {@code raw} is the formula's value before rounding and {@code score} the whole
 * number; both are {@code null} when there is not enough data (nothing to sum over, a division by zero, or a value
 * too large for a whole number). {@code sums} holds each Σ of the formula in evaluation order.
 */
public record FormulaResult(BigDecimal raw, Integer score, List<Sum> sums) {

    public FormulaResult {
        sums = sums == null ? List.of() : List.copyOf(sums);
    }

    public static FormulaResult insufficient(List<Sum> sums) {
        return new FormulaResult(null, null, sums);
    }

    public boolean sufficientData() {
        return score != null;
    }

    /** One Σ: its body as text, the value of the body for every task type, and the total ({@code null} if unknown). */
    public record Sum(String expression, List<SumValue> values, BigDecimal total) {

        public Sum {
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /** The body of a Σ evaluated for one task type. */
    public record SumValue(String taskType, BigDecimal weight, BigDecimal average, BigDecimal value) {
    }
}
