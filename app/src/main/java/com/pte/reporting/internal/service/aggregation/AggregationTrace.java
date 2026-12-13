package com.pte.reporting.internal.service.aggregation;

import com.pte.reporting.domain.enums.Skill;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The full chain of an attempt's scores: task-type averages, one trace per tested skill, the Overall trace
 * ({@code null} unless all four skills were tested) and the formula used (null in snapshots published before formulas
 * became editable).
 */
public record AggregationTrace(List<TaskTypeAverageStep> taskTypeAverages, Map<Skill, SkillTrace> skills,
                               SkillTrace overall, FormulaUsed formula) {

    public AggregationTrace {
        taskTypeAverages = taskTypeAverages == null ? List.of() : List.copyOf(taskTypeAverages);
        skills = skills == null || skills.isEmpty() ? Map.of() : Collections.unmodifiableMap(new EnumMap<>(skills));
    }
}
