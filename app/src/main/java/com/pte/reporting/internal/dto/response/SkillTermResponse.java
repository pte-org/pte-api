package com.pte.reporting.internal.dto.response;

import java.math.BigDecimal;

/**
 * A weighted task type of a skill: the template weight and the task type's average. {@code excluded} task types have no
 * average yet and are left out of the formula's sums. {@code contribution} is null for an editable formula, whose
 * per-task-type values are in the skill's {@code sums}.
 */
public record SkillTermResponse(String taskType, BigDecimal weight, BigDecimal average, BigDecimal contribution,
                                boolean excluded) {
}
