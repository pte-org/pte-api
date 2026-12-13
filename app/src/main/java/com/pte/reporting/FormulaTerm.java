package com.pte.reporting;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * One task type a sum in a skill score formula runs over: its weight for the skill being scored ({@code w}) and its
 * 0-100 average ({@code avg}). The caller passes only task types with a positive weight and an average.
 */
public record FormulaTerm(String taskType, BigDecimal weight, BigDecimal average) {

    public FormulaTerm {
        Objects.requireNonNull(taskType, "taskType");
        Objects.requireNonNull(weight, "weight");
        Objects.requireNonNull(average, "average");
    }
}
