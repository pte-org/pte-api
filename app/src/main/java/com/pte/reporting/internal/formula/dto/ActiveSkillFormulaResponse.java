package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.internal.formula.FormulaBlock;

import java.util.List;

/** The formula in force, as anyone may read it: nothing about who wrote or approved it. */
public record ActiveSkillFormulaResponse(
        int versionNo,
        List<FormulaBlock> blocks,
        String expression,
        ScoreRounding rounding,
        Integer scaleMin,
        Integer scaleMax) {
}
