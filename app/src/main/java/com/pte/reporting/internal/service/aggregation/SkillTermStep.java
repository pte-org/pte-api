package com.pte.reporting.internal.service.aggregation;

import java.math.BigDecimal;

/**
 * One weighted task type of a skill: its weight from the pinned exam template and its average. {@code excluded} means
 * the task type has no average yet (nothing scored, no blank), so it is left out of the formula's sums; its average is
 * then null. {@code contribution} = weight × average / 100 is filled only in snapshots published with the formula that
 * was built into the code.
 */
public record SkillTermStep(String taskType, BigDecimal weight, BigDecimal average, BigDecimal contribution,
                            boolean excluded) {
}
