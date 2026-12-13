package com.pte.reporting.internal.formula;

/**
 * One reason a formula cannot be used. {@code blockPath} points at the block, as child indexes from the top level joined
 * by dots (for example {@code 4.0.2}), so the editor can mark it; it is empty for the formula as a whole.
 */
public record FormulaError(String blockPath, String code) {
}
