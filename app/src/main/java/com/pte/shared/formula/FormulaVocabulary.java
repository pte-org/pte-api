package com.pte.shared.formula;

import java.util.Set;

/**
 * What one kind of formula may refer to. Where Σ is offered, the variables stand for the values of the term being
 * added up, so they are only allowed inside it; without Σ they may appear anywhere.
 */
public record FormulaVocabulary(Set<String> variables, boolean sumAllowed) {

    public FormulaVocabulary {
        variables = Set.copyOf(variables);
    }

    boolean knows(String name) {
        return name != null && variables.contains(name);
    }
}
