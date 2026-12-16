package com.pte.reporting.internal.dto.request;

import com.pte.reporting.internal.constant.ReportingConstants;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Task-type averages (0-100, the average of a task type's item scores) to turn into skill and Overall scores with a
 * platform template's weights. Without {@code templatePublicId} the ACTIVE platform template is used; a task type
 * left out has no average and is excluded, as in a real attempt.
 */
public record ScoreSimulationRequest(
        UUID templatePublicId,
        @NotNull(message = ReportingConstants.TASK_TYPE_AVERAGES_REQUIRED)
        Map<String, @NotNull @DecimalMin(value = "0", message = ReportingConstants.TASK_TYPE_AVERAGE_RANGE)
                @DecimalMax(value = "100", message = ReportingConstants.TASK_TYPE_AVERAGE_RANGE) BigDecimal>
                taskTypeAverages,
        UUID formulaVersionPublicId) {
}
