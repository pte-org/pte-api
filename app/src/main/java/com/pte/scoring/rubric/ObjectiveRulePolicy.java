package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.shared.formula.ScoreRounding;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The policy of an answer-key rule as a rubric version sets it: how much of an item a partly right answer earns. The
 * mechanics (how an answer is read and what one unit is) stay in the objective scorers; only these choices vary.
 * Each field matters to one rule family ({@link ObjectiveRuleFamily}); the others keep the default.
 *
 * <p>An item score never goes below 0: the raw item score is 0-100 everywhere downstream, so a penalty only lowers
 * a partly right answer towards 0, and a version may not give more than 100 points for a fully right answer.
 *
 * @param credit        CHOICES and GAPS: credit per right unit, or only when the whole answer is right
 * @param rightPoints   CHOICES, ORDER, GAPS and DICTATION: points per right unit (selection, adjacent pair, gap or
 *                      word), before the sum is shared out over the units of a fully right answer
 * @param wrongPoints   CHOICES: points taken off per wrong selection, shared out the same way (0: no negative marking)
 * @param caseSensitive TYPED_GAPS and DICTATION: whether "London" and "london" differ
 * @param wordOrder     DICTATION: whether the words must keep the reference order
 * @param rightScore    SINGLE_CHOICE: the item score (0-100) of the right option
 * @param wrongScore    SINGLE_CHOICE: the item score (0-100) of a wrong option, never above {@code rightScore}; a
 *                      missing answer always scores 0
 * @param rounding      every family but SINGLE_CHOICE: how a partly right answer's points round to a whole item
 *                      score (half up, Pearson's, or half down); all or nothing never rounds
 */
public record ObjectiveRulePolicy(Credit credit, BigDecimal rightPoints, BigDecimal wrongPoints,
                                  boolean caseSensitive, WordOrder wordOrder, int rightScore, int wrongScore,
                                  ScoreRounding rounding) {

    /** Today's rules, from the Pearson Score Guide: the default of every answer-key task type. */
    public static final ObjectiveRulePolicy DEFAULT = new ObjectiveRulePolicy(Credit.PARTIAL,
            BigDecimal.valueOf(ObjectiveRuleConstants.FULL_SCORE), BigDecimal.valueOf(ObjectiveRuleConstants.FULL_SCORE),
            false, WordOrder.IN_ORDER);

    public enum Credit { PARTIAL, ALL_OR_NOTHING }

    public enum WordOrder { IN_ORDER, ANY_ORDER }

    public ObjectiveRulePolicy {
        Objects.requireNonNull(credit, "credit");
        Objects.requireNonNull(wordOrder, "wordOrder");
        Objects.requireNonNull(rounding, "rounding");
        rightPoints = plain(Objects.requireNonNull(rightPoints, "rightPoints"));
        wrongPoints = plain(Objects.requireNonNull(wrongPoints, "wrongPoints"));
    }

    /** A policy with the default single-choice scores (right 100, wrong 0) and rounding (half up). */
    public ObjectiveRulePolicy(Credit credit, BigDecimal rightPoints, BigDecimal wrongPoints,
                               boolean caseSensitive, WordOrder wordOrder) {
        this(credit, rightPoints, wrongPoints, caseSensitive, wordOrder,
                ObjectiveRuleConstants.FULL_SCORE, 0);
    }

    /** A policy with the default rounding (half up). */
    public ObjectiveRulePolicy(Credit credit, BigDecimal rightPoints, BigDecimal wrongPoints,
                               boolean caseSensitive, WordOrder wordOrder, int rightScore, int wrongScore) {
        this(credit, rightPoints, wrongPoints, caseSensitive, wordOrder, rightScore, wrongScore,
                ScoreRounding.HALF_UP);
    }

    /**
     * Points without trailing zeros and never in exponent form ({@code 100}, {@code 50.5}), so equal amounts are
     * equal records and read back the way they were typed.
     */
    public static BigDecimal plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    /**
     * Right units without a penalty (gaps, adjacent paragraph pairs, dictated words): all or nothing needs every
     * unit; otherwise {@code rightPoints × earned ÷ total}, rounded by the policy. The default (100, half up) is
     * Pearson's share.
     */
    public int partial(int earned, int total) {
        if (total <= 0) {
            return 0;
        }
        if (credit == Credit.ALL_OR_NOTHING) {
            return earned >= total ? ObjectiveRuleConstants.FULL_SCORE : 0;
        }
        if (earned <= 0) {
            return 0;
        }
        return rightPoints.multiply(BigDecimal.valueOf(earned))
                .divide(BigDecimal.valueOf(total), 0, rounding.mode()).intValueExact();
    }

    /**
     * Selections against a key (multiple choice, highlighted words): all or nothing needs every right unit and no
     * wrong one; otherwise {@code max(rightPoints × right − wrongPoints × wrong, 0) ÷ total}, rounded by the policy.
     */
    public int choices(int right, int wrong, int total) {
        if (total <= 0) {
            return 0;
        }
        if (credit == Credit.ALL_OR_NOTHING) {
            return right >= total && wrong == 0 ? ObjectiveRuleConstants.FULL_SCORE : 0;
        }
        BigDecimal earned = rightPoints.multiply(BigDecimal.valueOf(right))
                .subtract(wrongPoints.multiply(BigDecimal.valueOf(wrong)));
        if (earned.signum() <= 0) {
            return 0;
        }
        return earned.divide(BigDecimal.valueOf(total), 0, rounding.mode()).intValueExact();
    }
}
