package com.pte.scoring.internal.rubric.objective;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.scoring.internal.rubric.dto.ObjectiveRuleResponse;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.ObjectiveRule;
import com.pte.scoring.rubric.ObjectiveRuleDescriber;
import com.pte.scoring.rubric.ObjectiveRuleFamily;
import com.pte.scoring.rubric.ObjectiveRulePolicy;

/** The read view of an answer-key task type's rule in one rubric version. */
public final class ObjectiveRuleResponses {

    private ObjectiveRuleResponses() {
    }

    /** Null for a task type scored by traits. */
    public static ObjectiveRuleResponse of(EffectiveRubric rubric) {
        ObjectiveRule rule = rubric.task().objectiveRule();
        if (rule == null) {
            return null;
        }
        ObjectiveRulePolicy policy = rubric.objectivePolicy();
        ObjectiveRuleDescriber.Text text = ObjectiveRuleDescriber.describe(rule.family(), policy);
        return new ObjectiveRuleResponse(rule.code(), text.vi(), text.en(),
                rule.family().fields().stream().map(ObjectiveRuleFamily.Field::key).toList(),
                policy.credit().name(), policy.wrongPenalty(), ObjectiveRuleConstants.MAX_WRONG_PENALTY,
                policy.orderUnit().name(), policy.caseSensitive(), policy.wordOrder().name(),
                policy.rightScore(), policy.wrongScore(), policy.equals(ObjectiveRulePolicy.DEFAULT));
    }
}
