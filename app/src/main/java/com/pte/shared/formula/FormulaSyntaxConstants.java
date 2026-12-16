package com.pte.shared.formula;

/** Size limits and error codes every block formula shares. */
public final class FormulaSyntaxConstants {

    public static final int MAX_BLOCKS = 60;
    /** How many containers, {@code ( )} and Σ, may sit inside one another. */
    public static final int MAX_DEPTH = 4;
    public static final int MAX_INTEGER_DIGITS = 12;
    public static final int MAX_DECIMALS = 4;
    public static final int MAX_NUMBER_LENGTH = 24;

    public static final String FORMULA_EMPTY = "FORMULA_EMPTY";
    public static final String FORMULA_BLOCK_INVALID = "FORMULA_BLOCK_INVALID";
    public static final String FORMULA_NUMBER_INVALID = "FORMULA_NUMBER_INVALID";
    public static final String FORMULA_OPERAND_EXPECTED = "FORMULA_OPERAND_EXPECTED";
    public static final String FORMULA_OPERATOR_EXPECTED = "FORMULA_OPERATOR_EXPECTED";
    public static final String FORMULA_VARIABLE_OUTSIDE_SUM = "FORMULA_VARIABLE_OUTSIDE_SUM";
    public static final String FORMULA_NESTED_SUM = "FORMULA_NESTED_SUM";
    public static final String FORMULA_TOO_MANY_BLOCKS = "FORMULA_TOO_MANY_BLOCKS";
    public static final String FORMULA_TOO_DEEP = "FORMULA_TOO_DEEP";

    private FormulaSyntaxConstants() {
    }
}
