package com.pte.scoring.internal.rubric.catalog;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.rubric.ObjectiveRule;
import com.pte.scoring.rubric.ObjectiveRuleFamily;
import com.pte.scoring.rubric.TaskRubric;

import java.util.List;
import java.util.Set;

/**
 * The twelve answer-key task types (Score Guide pp.40, 44). They have no traits: each names its rule family, the
 * rubric version sets the family's policy, and the objective scorers apply it.
 */
final class ObjectiveRubrics {
    private static final String R = RubricConstants.SKILL_READING;
    private static final String L = RubricConstants.SKILL_LISTENING;
    private static final String W = RubricConstants.SKILL_WRITING;

    private ObjectiveRubrics() {
    }

    static List<TaskRubric> all() {
        return List.of(
                rule(ScoringConstants.TASK_TYPE_MC_READING_SINGLE, Set.of(R), ObjectiveRuleFamily.SINGLE_CHOICE),
                rule(ScoringConstants.TASK_TYPE_MC_READING_MULTIPLE, Set.of(R), ObjectiveRuleFamily.CHOICES),
                rule(ScoringConstants.TASK_TYPE_RE_ORDER_PARAGRAPHS, Set.of(R), ObjectiveRuleFamily.ORDER),
                rule(ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_DRAG_AND_DROP, Set.of(R), ObjectiveRuleFamily.GAPS),
                rule(ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_DROPDOWN, Set.of(R), ObjectiveRuleFamily.GAPS),
                rule(ScoringConstants.TASK_TYPE_MC_LISTENING_SINGLE, Set.of(L), ObjectiveRuleFamily.SINGLE_CHOICE),
                rule(ScoringConstants.TASK_TYPE_MC_LISTENING_MULTIPLE, Set.of(L), ObjectiveRuleFamily.CHOICES),
                rule(ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_TYPE_IN, Set.of(L), ObjectiveRuleFamily.TYPED_GAPS),
                rule(ScoringConstants.TASK_TYPE_HIGHLIGHT_CORRECT_SUMMARY, Set.of(L, R),
                        ObjectiveRuleFamily.SINGLE_CHOICE),
                rule(ScoringConstants.TASK_TYPE_SELECT_MISSING_WORD, Set.of(L), ObjectiveRuleFamily.SINGLE_CHOICE),
                rule(ScoringConstants.TASK_TYPE_HIGHLIGHT_INCORRECT_WORDS, Set.of(L, R),
                        ObjectiveRuleFamily.WORD_CHOICES),
                rule(ScoringConstants.TASK_TYPE_WRITE_FROM_DICTATION, Set.of(L, W), ObjectiveRuleFamily.DICTATION));
    }

    private static TaskRubric rule(String type, Set<String> skills, ObjectiveRuleFamily family) {
        return new TaskRubric(type, skills, List.of(), Set.of(), null, new ObjectiveRule(family));
    }
}
