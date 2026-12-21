package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;

import java.util.Objects;

/**
 * The policy of an answer-key rule as a rubric version sets it: how much of an item a partly right answer earns. The
 * mechanics (how an answer is read and what one unit is) stay in the objective scorers; only these choices vary.
 * Each field matters to one rule family ({@link ObjectiveRuleFamily}); the others keep the default.
 *
 * <p>An item score never goes below 0%: the raw item score is 0-100 everywhere downstream, so a penalty only lowers
 * a partly right answer towards 0.
 *
 * @param credit        CHOICES and GAPS: credit per right unit, or only when the whole answer is right
 * @param wrongPenalty  CHOICES: units taken off per wrong selection (0 means no negative marking)
 * @param orderUnit     ORDER: what counts as one right unit of a paragraph order
 * @param caseSensitive TYPED_GAPS and DICTATION: whether "London" and "london" differ
 * @param wordOrder     DICTATION: whether the words must keep the reference order
 * @param rightScore    SINGLE_CHOICE: the item score (0-100) of the right option
 * @param wrongScore    SINGLE_CHOICE: the item score (0-100) of a wrong option, never above {@code rightScore}; a
 *                      missing answer always scores 0
 */
public record ObjectiveRulePolicy(Credit credit, int wrongPenalty, OrderUnit orderUnit, boolean caseSensitive,
                                  WordOrder wordOrder, int rightScore, int wrongScore) {

    /** Today's rules, from the Pearson Score Guide: the default of every answer-key task type. */
    public static final ObjectiveRulePolicy DEFAULT = new ObjectiveRulePolicy(Credit.PARTIAL,
            ObjectiveRuleConstants.DEFAULT_WRONG_PENALTY, OrderUnit.ADJACENT_PAIRS, false, WordOrder.IN_ORDER);

    public enum Credit { PARTIAL, ALL_OR_NOTHING }

    public enum OrderUnit { ADJACENT_PAIRS, POSITIONS, ALL_OR_NOTHING }

    public enum WordOrder { IN_ORDER, ANY_ORDER }

    public ObjectiveRulePolicy {
        Objects.requireNonNull(credit, "credit");
        Objects.requireNonNull(orderUnit, "orderUnit");
        Objects.requireNonNull(wordOrder, "wordOrder");
    }

    /** A policy with the default single-choice scores (right 100%, wrong 0%). */
    public ObjectiveRulePolicy(Credit credit, int wrongPenalty, OrderUnit orderUnit, boolean caseSensitive,
                               WordOrder wordOrder) {
        this(credit, wrongPenalty, orderUnit, caseSensitive, wordOrder, ObjectiveRuleConstants.FULL_SCORE, 0);
    }

    /** The share of an item earned for {@code earned} right units out of {@code total}, as a 0-100 score. */
    public int share(int earned, int total) {
        if (total <= 0) {
            return 0;
        }
        if (credit == Credit.ALL_OR_NOTHING) {
            return earned >= total ? ObjectiveRuleConstants.FULL_SCORE : 0;
        }
        return Math.round((float) ObjectiveRuleConstants.FULL_SCORE * Math.max(earned, 0) / total);
    }

    /**
     * Selections against a key (multiple choice, highlighted words): all or nothing needs every right unit and no
     * wrong one; otherwise each wrong selection takes {@code wrongPenalty} right units off, never below 0.
     */
    public int choices(int right, int wrong, int total) {
        if (credit == Credit.ALL_OR_NOTHING) {
            return right >= total && wrong == 0 && total > 0 ? ObjectiveRuleConstants.FULL_SCORE : 0;
        }
        return share(right - wrongPenalty * wrong, total);
    }
}
