package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.shared.formula.ScoreRounding;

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
        Text rule = rule(family, policy);
        return family.fields().contains(ObjectiveRuleFamily.Field.ROUNDING)
                && policy.credit() == ObjectiveRulePolicy.Credit.PARTIAL ? rounded(rule, policy) : rule;
    }

    private static Text rule(ObjectiveRuleFamily family, ObjectiveRulePolicy policy) {
        return switch (family) {
            case SINGLE_CHOICE -> singleChoice(policy);
            case CHOICES -> choices(policy, false);
            case WORD_CHOICES -> choices(policy, true);
            case ORDER -> points(new Text(ObjectiveRuleConstants.ORDER_PAIRS_VI, ObjectiveRuleConstants.ORDER_PAIRS_EN),
                    policy);
            case GAPS -> sentence(gaps(policy), new Text("", ""));
            case TYPED_GAPS -> sentence(gaps(policy), policy.caseSensitive()
                    ? new Text(ObjectiveRuleConstants.TYPED_MATCH_CASE_VI, ObjectiveRuleConstants.TYPED_MATCH_CASE_EN)
                    : new Text(ObjectiveRuleConstants.TYPED_IGNORE_CASE_VI, ObjectiveRuleConstants.TYPED_IGNORE_CASE_EN));
            case DICTATION -> sentence(points(policy.wordOrder() == ObjectiveRulePolicy.WordOrder.IN_ORDER
                    ? new Text(ObjectiveRuleConstants.DICTATION_IN_ORDER_VI, ObjectiveRuleConstants.DICTATION_IN_ORDER_EN)
                    : new Text(ObjectiveRuleConstants.DICTATION_ANY_ORDER_VI, ObjectiveRuleConstants.DICTATION_ANY_ORDER_EN),
                    policy),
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
        Text template;
        if (policy.wrongPoints().signum() == 0) {
            template = words ? new Text(ObjectiveRuleConstants.WORDS_NO_PENALTY_VI, ObjectiveRuleConstants.WORDS_NO_PENALTY_EN)
                    : new Text(ObjectiveRuleConstants.CHOICES_NO_PENALTY_VI, ObjectiveRuleConstants.CHOICES_NO_PENALTY_EN);
        } else {
            template = words ? new Text(ObjectiveRuleConstants.WORDS_PENALTY_VI, ObjectiveRuleConstants.WORDS_PENALTY_EN)
                    : new Text(ObjectiveRuleConstants.CHOICES_PENALTY_VI, ObjectiveRuleConstants.CHOICES_PENALTY_EN);
        }
        return points(template, policy);
    }

    /** Fills in the points of a right and a wrong unit; Vietnamese writes a decimal comma (12,5), English a point. */
    private static Text points(Text template, ObjectiveRulePolicy policy) {
        String right = policy.rightPoints().toPlainString();
        String wrong = policy.wrongPoints().toPlainString();
        return new Text(template.vi().replace(ObjectiveRuleConstants.RIGHT_TOKEN, right.replace('.', ','))
                .replace(ObjectiveRuleConstants.WRONG_TOKEN, wrong.replace('.', ',')),
                template.en().replace(ObjectiveRuleConstants.RIGHT_TOKEN, right)
                        .replace(ObjectiveRuleConstants.WRONG_TOKEN, wrong));
    }

    private static Text gaps(ObjectiveRulePolicy policy) {
        return policy.credit() == ObjectiveRulePolicy.Credit.ALL_OR_NOTHING
                ? new Text(ObjectiveRuleConstants.GAPS_ALL_VI, ObjectiveRuleConstants.GAPS_ALL_EN)
                : points(new Text(ObjectiveRuleConstants.GAPS_PARTIAL_VI, ObjectiveRuleConstants.GAPS_PARTIAL_EN), policy);
    }

    /** Adds how a partly right answer rounds, before the rule's closing full stop. */
    private static Text rounded(Text rule, ObjectiveRulePolicy policy) {
        Text phrase = policy.rounding() == ScoreRounding.HALF_DOWN
                ? new Text(ObjectiveRuleConstants.ROUNDING_HALF_DOWN_VI, ObjectiveRuleConstants.ROUNDING_HALF_DOWN_EN)
                : new Text(ObjectiveRuleConstants.ROUNDING_HALF_UP_VI, ObjectiveRuleConstants.ROUNDING_HALF_UP_EN);
        return sentence(new Text(withoutEnd(rule.vi()), withoutEnd(rule.en())), phrase);
    }

    private static String withoutEnd(String text) {
        return text.endsWith(ObjectiveRuleConstants.SENTENCE_END)
                ? text.substring(0, text.length() - ObjectiveRuleConstants.SENTENCE_END.length()) : text;
    }

    private static Text sentence(Text head, Text tail) {
        return new Text(head.vi() + tail.vi() + ObjectiveRuleConstants.SENTENCE_END,
                head.en() + tail.en() + ObjectiveRuleConstants.SENTENCE_END);
    }
}
