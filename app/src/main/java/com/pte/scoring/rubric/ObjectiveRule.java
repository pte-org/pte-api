package com.pte.scoring.rubric;

/**
 * Which kind of answer-key rule a task type uses. What a partly right answer earns is the version's
 * {@link ObjectiveRulePolicy}; the executable rule stays in the objective scorers.
 */
public record ObjectiveRule(ObjectiveRuleFamily family) {

    /** The family's name, the stable code traces and reports carry. */
    public String code() {
        return family.name();
    }
}
