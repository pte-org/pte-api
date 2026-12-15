package com.pte.scoring.rubric;

import com.pte.shared.formula.ExactEvaluator;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.FormulaVocabulary;
import com.pte.shared.formula.Fraction;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What an item score formula may refer to and what it gives for one set of trait points. Each trait of the task type
 * offers two names: its points ({@code score:CONTENT}) and its maximum for that answer ({@code max:CONTENT}). The
 * result is the item score before rounding, meant to lie in 0-100.
 */
public final class ItemFormula {

    public static final String SCORE_PREFIX = "score:";
    public static final String MAX_PREFIX = "max:";

    private ItemFormula() {
    }

    public static FormulaVocabulary vocabulary(TaskRubric task) {
        Set<String> names = new HashSet<>();
        task.traits().forEach(trait -> {
            names.add(SCORE_PREFIX + trait.key());
            names.add(MAX_PREFIX + trait.key());
        });
        return new FormulaVocabulary(names, false);
    }

    /** Σ achieved / Σ maximum × 100, so a trait counts as much as its maximum: the formula of a task without one. */
    public static Fraction defaultValue(List<TraitContribution> contributions) {
        long achieved = 0;
        long maximum = 0;
        for (TraitContribution contribution : contributions) {
            achieved += contribution.achieved();
            maximum += contribution.max();
        }
        return new Fraction(BigInteger.valueOf(achieved).multiply(BigInteger.valueOf(100)),
                BigInteger.valueOf(maximum));
    }

    /** Empty when the formula divides by zero. */
    public static Optional<Fraction> value(FormulaExpression formula, List<TraitContribution> contributions) {
        Map<String, Integer> variables = new HashMap<>();
        contributions.forEach(contribution -> {
            variables.put(SCORE_PREFIX + contribution.key(), contribution.achieved());
            variables.put(MAX_PREFIX + contribution.key(), contribution.max());
        });
        return ExactEvaluator.evaluate(formula, variables);
    }
}
