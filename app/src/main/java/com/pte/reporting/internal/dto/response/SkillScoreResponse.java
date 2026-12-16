package com.pte.reporting.internal.dto.response;

import java.math.BigDecimal;

/** {@code scaleMin}/{@code scaleMax} are the range the score is on, for display; null when there is none. */
public record SkillScoreResponse(String skill, Integer score, boolean sufficientData, BigDecimal appliedWeight,
                                 Integer scaleMin, Integer scaleMax) {

    /** Compatibility constructor for clients that only provide the score fields. */
    public SkillScoreResponse(String skill, Integer score, boolean sufficientData) {
        this(skill, score, sufficientData, null, null, null);
    }
}
