package com.pte.reporting.internal.service.aggregation;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.internal.formula.FormulaBlock;

import java.util.List;

/** The formula a set of scores was computed with, kept with them so a published report explains itself. */
public record FormulaUsed(int versionNo, String expression, ScoreRounding rounding, List<FormulaBlock> blocks) {
}
