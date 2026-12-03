package com.pte.billing.domain.enums;

/** How an application question is answered, and therefore how its answer is validated. */
public enum ApplicationQuestionType {
    /** One line of free text. */
    TEXT,
    /** Several lines of free text. */
    LONG_TEXT,
    /** A whole number, optionally bounded by the question's min and max. */
    NUMBER,
    /** A calendar year between 1900 and the current year. */
    YEAR,
    /** An http or https link. */
    URL,
    /** One of a short list of options the admin wrote, in both languages. */
    SINGLE_CHOICE
}
