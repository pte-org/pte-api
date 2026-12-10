package com.pte.itembank.internal.generation.validate;

/**
 * One validation failure. Code is machine-readable; message is for human display. An advisory issue is an editorial
 * rule (a length, a count, a style) that the task type's prompt now governs: it is reported but never blocks a draft,
 * so what the people who write the prompts decide is what the system follows.
 */
public record ValidationIssue(String code, String message, boolean advisory) {

    public ValidationIssue(String code, String message) {
        this(code, message, false);
    }

    /** An editorial rule the prompt governs: shown, never blocking. */
    public static ValidationIssue advice(String code, String message) {
        return new ValidationIssue(code, message, true);
    }
}
