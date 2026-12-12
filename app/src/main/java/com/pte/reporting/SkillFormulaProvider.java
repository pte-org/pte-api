package com.pte.reporting;

/** The formula in force, for every module that scores a skill. */
public interface SkillFormulaProvider {

    /** The ACTIVE version. Fails rather than falling back to a built-in formula when there is none. */
    SkillFormula active();
}
