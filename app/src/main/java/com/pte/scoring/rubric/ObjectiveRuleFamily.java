package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;

import java.util.List;

/**
 * The kinds of answer-key rule, and which {@link ObjectiveRulePolicy} fields each one lets a rubric version set.
 * The field names are the keys of a task type's {@code objectiveRule} parameter.
 */
public enum ObjectiveRuleFamily {
    /** One right option: the answer is right or wrong; a version sets what each scores. */
    SINGLE_CHOICE(List.of(Field.RIGHT_SCORE, Field.WRONG_SCORE)),
    /** Several right options to choose (multiple choice). */
    CHOICES(List.of(Field.CREDIT, Field.WRONG_PENALTY)),
    /** Wrong words to pick out of a transcript; scored like {@link #CHOICES}, described in words. */
    WORD_CHOICES(List.of(Field.CREDIT, Field.WRONG_PENALTY)),
    /** Paragraphs put in order. */
    ORDER(List.of(Field.ORDER_UNIT)),
    /** Gaps filled from given options. */
    GAPS(List.of(Field.CREDIT)),
    /** Gaps filled by typing. */
    TYPED_GAPS(List.of(Field.CREDIT, Field.CASE_SENSITIVE)),
    /** A dictated sentence typed back. */
    DICTATION(List.of(Field.WORD_ORDER, Field.CASE_SENSITIVE));

    /** A policy field a family may set; {@code key} is its name in the stored parameters and the API. */
    public enum Field {
        CREDIT("credit"), WRONG_PENALTY("wrongPenalty"), ORDER_UNIT("orderUnit"), CASE_SENSITIVE("caseSensitive"),
        WORD_ORDER("wordOrder"), RIGHT_SCORE("rightScore"), WRONG_SCORE("wrongScore");

        private final String key;

        Field(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private final List<Field> fields;

    ObjectiveRuleFamily(List<Field> fields) {
        this.fields = fields;
    }

    public List<Field> fields() {
        return fields;
    }

    /**
     * Whether a version may score this family with {@code policy}: the penalty within 0..MAX, single-choice scores
     * within 0..100 with the wrong one not above the right one, and every field the
     * family does not use left at its default, so a stored policy never carries a choice nothing applies.
     */
    public boolean allows(ObjectiveRulePolicy policy) {
        ObjectiveRulePolicy fallback = ObjectiveRulePolicy.DEFAULT;
        return policy.wrongPenalty() >= 0 && policy.wrongPenalty() <= ObjectiveRuleConstants.MAX_WRONG_PENALTY
                && policy.wrongScore() >= 0 && policy.wrongScore() <= policy.rightScore()
                && policy.rightScore() <= ObjectiveRuleConstants.FULL_SCORE
                && (fields.contains(Field.CREDIT) || policy.credit() == fallback.credit())
                && (fields.contains(Field.WRONG_PENALTY) || policy.wrongPenalty() == fallback.wrongPenalty())
                && (fields.contains(Field.ORDER_UNIT) || policy.orderUnit() == fallback.orderUnit())
                && (fields.contains(Field.CASE_SENSITIVE) || policy.caseSensitive() == fallback.caseSensitive())
                && (fields.contains(Field.WORD_ORDER) || policy.wordOrder() == fallback.wordOrder())
                && (fields.contains(Field.RIGHT_SCORE) || policy.rightScore() == fallback.rightScore())
                && (fields.contains(Field.WRONG_SCORE) || policy.wrongScore() == fallback.wrongScore());
    }
}
