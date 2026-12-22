package com.pte.scoring.internal.rubric.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * How an answer-key task type is scored in one rubric version: its rule family ({@code code}), the policy the version
 * scores with, the description of that policy, and which policy fields the family lets an editor change
 * ({@code editableFields}, the parameter keys). {@code pearsonDefault} is true while the version keeps the default.
 */
public record ObjectiveRuleResponse(String code, String descriptionVi, String descriptionEn,
                                    List<String> editableFields, String credit, BigDecimal rightPoints,
                                    BigDecimal wrongPoints, boolean caseSensitive, String wordOrder,
                                    int rightScore, int wrongScore, String rounding, boolean pearsonDefault) {
}
