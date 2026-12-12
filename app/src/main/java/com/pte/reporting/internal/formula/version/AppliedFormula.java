package com.pte.reporting.internal.formula.version;

import com.pte.reporting.SkillFormula;
import com.pte.reporting.internal.formula.FormulaBlock;

import java.util.List;

/** The ACTIVE formula with what a report records about it: its version number and blocks. */
public record AppliedFormula(int versionNo, List<FormulaBlock> blocks, SkillFormula formula) {
}
