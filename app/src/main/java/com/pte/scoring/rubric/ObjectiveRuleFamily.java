package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;

import java.math.BigDecimal;
import java.util.List;

/**
 * The kinds of answer-key rule, and which {@link ObjectiveRulePolicy} fields each one lets a rubric version set.
 * The field names are the keys of a task type's {@code objectiveRule} parameter.
 */
public enum ObjectiveRuleFamily {
    /** One right option: the answer is right or wrong; a version sets what each scores. */
    SINGLE_CHOICE(List.of(Field.RIGHT_SCORE, Field.WRONG_SCORE)),
    /** Several right options to choose (multiple choice). */
    CHOICES(List.of(Field.CREDIT, Field.RIGHT_POINTS, Field.WRONG_POINTS, Field.ROUNDING)),
    /** Wrong words to pick out of a transcript; scored like {@link #CHOICES}, described in words. */
    WORD_CHOICES(List.of(Field.CREDIT, Field.RIGHT_POINTS, Field.WRONG_POINTS, Field.ROUNDING)),
    /** Paragraphs put in order, scored by adjacent pairs. */
    ORDER(List.of(Field.RIGHT_POINTS, Field.ROUNDING)),
    /** Gaps filled from given options. */
    GAPS(List.of(Field.CREDIT, Field.RIGHT_POINTS, Field.ROUNDING)),
    /** Gaps filled by typing. */
    TYPED_GAPS(List.of(Field.CREDIT, Field.CASE_SENSITIVE, Field.RIGHT_POINTS, Field.ROUNDING)),
    /** A dictated sentence typed back. */
    DICTATION(List.of(Field.WORD_ORDER, Field.CASE_SENSITIVE, Field.RIGHT_POINTS, Field.ROUNDING));

    /** A policy field a family may set; {@code key} is its name in the stored parameters and the API. */
    public enum Field {
        CREDIT("credit"), RIGHT_POINTS("rightPoints"), WRONG_POINTS("wrongPoints"),
        CASE_SENSITIVE("caseSensitive"), WORD_ORDER("wordOrder"), RIGHT_SCORE("rightScore"), WRONG_SCORE("wrongScore"),
        ROUNDING("rounding");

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
     * Whether a version may score this family with {@code policy}: points not negative, with at most two
     * decimals, and the points of a right unit at most 100 (a fully right answer scores exactly them);
     * single-choice scores within 0..100 with the wrong one not above the right one; and every field the family does
     * not use left at its default, so a stored policy never carries a choice nothing applies.
     */
    public boolean allows(ObjectiveRulePolicy policy) {
        ObjectiveRulePolicy fallback = ObjectiveRulePolicy.DEFAULT;
        return pointsAllowed(policy.rightPoints()) && pointsAllowed(policy.wrongPoints())
                && policy.rightPoints().compareTo(BigDecimal.valueOf(ObjectiveRuleConstants.FULL_SCORE)) <= 0
                && policy.wrongScore() >= 0 && policy.wrongScore() <= policy.rightScore()
                && policy.rightScore() <= ObjectiveRuleConstants.FULL_SCORE
                && (fields.contains(Field.CREDIT) || policy.credit() == fallback.credit())
                && (fields.contains(Field.RIGHT_POINTS) || policy.rightPoints().equals(fallback.rightPoints()))
                && (fields.contains(Field.WRONG_POINTS) || policy.wrongPoints().equals(fallback.wrongPoints()))
                && (fields.contains(Field.CASE_SENSITIVE) || policy.caseSensitive() == fallback.caseSensitive())
                && (fields.contains(Field.WORD_ORDER) || policy.wordOrder() == fallback.wordOrder())
                && (fields.contains(Field.RIGHT_SCORE) || policy.rightScore() == fallback.rightScore())
                && (fields.contains(Field.WRONG_SCORE) || policy.wrongScore() == fallback.wrongScore())
                && (fields.contains(Field.ROUNDING) || policy.rounding() == fallback.rounding());
    }

    private static boolean pointsAllowed(BigDecimal points) {
        return points.signum() >= 0 && points.scale() <= ObjectiveRuleConstants.MAX_POINT_DECIMALS;
    }
}
