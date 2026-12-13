package com.pte.reporting.internal.formula;

import java.math.BigDecimal;

/** Limits, block symbols and error codes of the skill score formula. */
public final class FormulaConstants {

    public static final int MAX_BLOCKS = 60;
    public static final int MAX_NAME_LENGTH = 150;
    /** How many containers, {@code ( )} and Σ, may sit inside one another. */
    public static final int MAX_DEPTH = 4;
    public static final int MAX_INTEGER_DIGITS = 12;
    public static final int MAX_DECIMALS = 4;
    public static final int MAX_NUMBER_LENGTH = 24;
    public static final int DISPLAY_RANGE_STEPS = 100;

    public static final String VARIABLE_WEIGHT = "w";
    public static final String VARIABLE_AVERAGE = "avg";

    public static final String FORMULA_EMPTY = "FORMULA_EMPTY";
    public static final String FORMULA_BLOCK_INVALID = "FORMULA_BLOCK_INVALID";
    public static final String FORMULA_NUMBER_INVALID = "FORMULA_NUMBER_INVALID";
    public static final String FORMULA_OPERAND_EXPECTED = "FORMULA_OPERAND_EXPECTED";
    public static final String FORMULA_OPERATOR_EXPECTED = "FORMULA_OPERATOR_EXPECTED";
    public static final String FORMULA_VARIABLE_OUTSIDE_SUM = "FORMULA_VARIABLE_OUTSIDE_SUM";
    public static final String FORMULA_NESTED_SUM = "FORMULA_NESTED_SUM";
    public static final String FORMULA_TOO_MANY_BLOCKS = "FORMULA_TOO_MANY_BLOCKS";
    public static final String FORMULA_TOO_DEEP = "FORMULA_TOO_DEEP";


    public static final String FORMULA_INVALID = "SKILL_FORMULA_INVALID";
    public static final String VERSION_NOT_FOUND = "SKILL_FORMULA_VERSION_NOT_FOUND";
    public static final String VERSION_IMMUTABLE = "SKILL_FORMULA_VERSION_IMMUTABLE";
    public static final String VERSION_STATUS_INVALID = "SKILL_FORMULA_VERSION_STATUS_INVALID";
    public static final String VERSION_CONCURRENT_CHANGE = "SKILL_FORMULA_VERSION_CONCURRENT_CHANGE";
    public static final String SELF_APPROVAL_FORBIDDEN = "SKILL_FORMULA_SELF_APPROVAL_FORBIDDEN";
    public static final String ACTIVE_UNAVAILABLE = "SKILL_FORMULA_ACTIVE_UNAVAILABLE";

    public static final String AUDIT_AGGREGATE = "SkillScoreFormula";
    public static final String AUDIT_SUBMIT = "SKILL_FORMULA_SUBMIT";
    public static final String AUDIT_REJECT = "SKILL_FORMULA_REJECT";
    public static final String AUDIT_ACTIVATE = "SKILL_FORMULA_ACTIVATE";
    public static final String AUDIT_SUBMIT_SUMMARY = "Skill score formula submitted";
    public static final String AUDIT_REJECT_SUMMARY = "Skill score formula rejected";
    public static final String AUDIT_ACTIVATE_SUMMARY = "Skill score formula activated";

    public static final String API_PATH = "/api/v1/skill-score-formulas";
    public static final int MAX_REQUEST_BYTES = 32 * 1024;
    public static final String REQUEST_TOO_LARGE = "SKILL_FORMULA_REQUEST_TOO_LARGE";

    /** The four communicative skills: an evaluation needs all of them, since Overall is their mean. */
    public static final int SKILL_COUNT = 4;
    public static final int MAX_TERMS_PER_SKILL = 40;
    public static final int MAX_SKILL_NAME_LENGTH = 32;
    public static final int MAX_TASK_TYPE_LENGTH = 64;
    public static final String TERM_MIN = "0";
    public static final String TERM_MAX = "100";
    public static final int TERM_INTEGER_DIGITS = 3;
    /** Room for an average computed in a browser; also keeps tiny exponents out of exact addition. */
    public static final int TERM_DECIMALS = 20;
    /** The weight of the one task type behind the general score scale, shown where no template applies. */
    public static final BigDecimal NOMINAL_WEIGHT = BigDecimal.valueOf(100);

    public static final String AUDIT_DISCARD = "SKILL_FORMULA_DISCARD";
    public static final String AUDIT_DISCARD_SUMMARY = "Skill score formula draft discarded";

    private FormulaConstants() {
    }
}
