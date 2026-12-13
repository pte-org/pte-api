package com.pte.reporting.internal.service.aggregation;

import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.domain.enums.Skill;

import java.util.Map;

/**
 * What scores an exam: the formula and the scales it gives with that exam template's weights. It does not depend on a
 * student, so a cohort builds it once per template; see {@link AggregationCore#basis}.
 */
public record ScoringBasis(SkillFormula formula, FormulaUsed used, Map<Skill, ScoreRange> skillScales,
                           ScoreRange overallScale) {
}
