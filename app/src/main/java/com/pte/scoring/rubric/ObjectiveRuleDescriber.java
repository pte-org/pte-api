package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;

/**
 * The words for an answer-key rule under a policy, in Vietnamese and English. Built from the policy that scores, so
 * every screen states the rule as it is applied.
 */
public final class ObjectiveRuleDescriber {

    /** One description in both languages. */
    public record Text(String vi, String en) {
    }

    private ObjectiveRuleDescriber() {
    }

    public static Text describe(ObjectiveRuleFamily family, ObjectiveRulePolicy policy) {
        return switch (family) {
            case SINGLE_CHOICE -> singleChoice(policy);
            case CHOICES -> choices(policy, false);
            case WORD_CHOICES -> choices(policy, true);
            case ORDER -> order(policy);
            case GAPS -> sentence(gaps(policy), new Text("", ""));
            case TYPED_GAPS -> sentence(gaps(policy), policy.caseSensitive()
                    ? new Text(ObjectiveRuleConstants.TYPED_MATCH_CASE_VI, ObjectiveRuleConstants.TYPED_MATCH_CASE_EN)
                    : new Text(ObjectiveRuleConstants.TYPED_IGNORE_CASE_VI, ObjectiveRuleConstants.TYPED_IGNORE_CASE_EN));
            case DICTATION -> sentence(policy.wordOrder() == ObjectiveRulePolicy.WordOrder.IN_ORDER
                    ? new Text(ObjectiveRuleConstants.DICTATION_IN_ORDER_VI, ObjectiveRuleConstants.DICTATION_IN_ORDER_EN)
                    : new Text(ObjectiveRuleConstants.DICTATION_ANY_ORDER_VI, ObjectiveRuleConstants.DICTATION_ANY_ORDER_EN),
                    policy.caseSensitive()
                    ? new Text(ObjectiveRuleConstants.DICTATION_MATCH_CASE_VI, ObjectiveRuleConstants.DICTATION_MATCH_CASE_EN)
                    : new Text(ObjectiveRuleConstants.DICTATION_IGNORE_CASE_VI,
                            ObjectiveRuleConstants.DICTATION_IGNORE_CASE_EN));
        };
    }

    private static Text singleChoice(ObjectiveRulePolicy policy) {
        if (policy.wrongScore() > 0) {
            return scores(new Text(ObjectiveRuleConstants.SINGLE_CHOICE_SCORES_VI,
                    ObjectiveRuleConstants.SINGLE_CHOICE_SCORES_EN), policy);
        }
        if (policy.rightScore() != ObjectiveRuleConstants.FULL_SCORE) {
            return scores(new Text(ObjectiveRuleConstants.SINGLE_CHOICE_RIGHT_VI,
                    ObjectiveRuleConstants.SINGLE_CHOICE_RIGHT_EN), policy);
        }
        return new Text(ObjectiveRuleConstants.SINGLE_CHOICE_VI, ObjectiveRuleConstants.SINGLE_CHOICE_EN);
    }

    private static Text scores(Text template, ObjectiveRulePolicy policy) {
        String right = String.valueOf(policy.rightScore());
        String wrong = String.valueOf(policy.wrongScore());
        return new Text(template.vi().replace(ObjectiveRuleConstants.RIGHT_TOKEN, right)
                .replace(ObjectiveRuleConstants.WRONG_TOKEN, wrong),
                template.en().replace(ObjectiveRuleConstants.RIGHT_TOKEN, right)
                        .replace(ObjectiveRuleConstants.WRONG_TOKEN, wrong));
    }

    private static Text choices(ObjectiveRulePolicy policy, boolean words) {
        if (policy.credit() == ObjectiveRulePolicy.Credit.ALL_OR_NOTHING) {
            return words ? new Text(ObjectiveRuleConstants.WORDS_ALL_VI, ObjectiveRuleConstants.WORDS_ALL_EN)
                    : new Text(ObjectiveRuleConstants.CHOICES_ALL_VI, ObjectiveRuleConstants.CHOICES_ALL_EN);
        }
        if (policy.wrongPenalty() == 0) {
            return words ? new Text(ObjectiveRuleConstants.WORDS_NO_PENALTY_VI, ObjectiveRuleConstants.WORDS_NO_PENALTY_EN)
                    : new Text(ObjectiveRuleConstants.CHOICES_NO_PENALTY_VI, ObjectiveRuleConstants.CHOICES_NO_PENALTY_EN);
        }
        if (policy.wrongPenalty() == 1) {
            return words ? new Text(ObjectiveRuleConstants.WORDS_PENALTY_ONE_VI, ObjectiveRuleConstants.WORDS_PENALTY_ONE_EN)
                    : new Text(ObjectiveRuleConstants.CHOICES_PENALTY_ONE_VI, ObjectiveRuleConstants.CHOICES_PENALTY_ONE_EN);
        }
        Text template = words ? new Text(ObjectiveRuleConstants.WORDS_PENALTY_VI, ObjectiveRuleConstants.WORDS_PENALTY_EN)
                : new Text(ObjectiveRuleConstants.CHOICES_PENALTY_VI, ObjectiveRuleConstants.CHOICES_PENALTY_EN);
        String penalty = String.valueOf(policy.wrongPenalty());
        return new Text(template.vi().replace(ObjectiveRuleConstants.PENALTY_TOKEN, penalty),
                template.en().replace(ObjectiveRuleConstants.PENALTY_TOKEN, penalty));
    }

    private static Text order(ObjectiveRulePolicy policy) {
        return switch (policy.orderUnit()) {
            case ADJACENT_PAIRS -> new Text(ObjectiveRuleConstants.ORDER_PAIRS_VI, ObjectiveRuleConstants.ORDER_PAIRS_EN);
            case POSITIONS -> new Text(ObjectiveRuleConstants.ORDER_POSITIONS_VI, ObjectiveRuleConstants.ORDER_POSITIONS_EN);
            case ALL_OR_NOTHING -> new Text(ObjectiveRuleConstants.ORDER_ALL_VI, ObjectiveRuleConstants.ORDER_ALL_EN);
        };
    }

    private static Text gaps(ObjectiveRulePolicy policy) {
        return policy.credit() == ObjectiveRulePolicy.Credit.ALL_OR_NOTHING
                ? new Text(ObjectiveRuleConstants.GAPS_ALL_VI, ObjectiveRuleConstants.GAPS_ALL_EN)
                : new Text(ObjectiveRuleConstants.GAPS_PARTIAL_VI, ObjectiveRuleConstants.GAPS_PARTIAL_EN);
    }

    private static Text sentence(Text head, Text tail) {
        return new Text(head.vi() + tail.vi() + ObjectiveRuleConstants.SENTENCE_END,
                head.en() + tail.en() + ObjectiveRuleConstants.SENTENCE_END);
    }
}
