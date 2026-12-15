package com.pte.shared.formula;

import com.pte.shared.formula.FormulaExpression.Binary;
import com.pte.shared.formula.FormulaExpression.Constant;
import com.pte.shared.formula.FormulaExpression.Group;
import com.pte.shared.formula.FormulaExpression.Sum;
import com.pte.shared.formula.FormulaExpression.Variable;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Works out a formula without Σ in exact fractions. Empty when it divides by zero anywhere. */
public final class ExactEvaluator {

    private ExactEvaluator() {
    }

    public static Optional<Fraction> evaluate(FormulaExpression expression, Map<String, Integer> variables) {
        return Optional.ofNullable(value(expression, variables));
    }

    private static Fraction value(FormulaExpression expression, Map<String, Integer> variables) {
        return switch (expression) {
            case Constant constant -> Fraction.of(constant.value());
            case Variable variable -> Fraction.of(Objects.requireNonNull(variables.get(variable.name()),
                    () -> "No value for " + variable.name()));
            case Group group -> value(group.inner(), variables);
            case Binary binary -> apply(binary, value(binary.left(), variables), value(binary.right(), variables));
            case Sum ignored -> throw new IllegalArgumentException("Σ needs terms and cannot be worked out here");
        };
    }

    private static Fraction apply(Binary binary, Fraction left, Fraction right) {
        if (left == null || right == null) {
            return null;
        }
        return switch (binary.operator()) {
            case ADD -> left.add(right);
            case SUBTRACT -> left.subtract(right);
            case MULTIPLY -> left.multiply(right);
            case DIVIDE -> right.isZero() ? null : left.divide(right);
        };
    }
}
