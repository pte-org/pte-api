package com.pte.reporting.internal.formula;

import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.shared.formula.FormulaExpression;
import com.pte.shared.formula.FormulaExpression.Binary;
import com.pte.shared.formula.FormulaExpression.Constant;
import com.pte.shared.formula.FormulaExpression.Group;
import com.pte.shared.formula.FormulaExpression.Sum;
import com.pte.shared.formula.FormulaExpression.Variable;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;

/**
 * One evaluation of a parsed formula. A value is {@code null} when it cannot be known (a division by zero), and that
 * carries through to the result. Multiplying and dividing round to 16 digits, adding and subtracting are exact: the
 * same arithmetic the hard-coded formula used, so the seeded formula gives the same scores.
 */
final class FormulaEvaluator {

    private static final MathContext MATH = MathContext.DECIMAL64;

    private final List<FormulaTerm> terms;
    private final List<FormulaResult.Sum> sums = new ArrayList<>();

    FormulaEvaluator(List<FormulaTerm> terms) {
        this.terms = terms;
    }

    BigDecimal value(FormulaExpression expression) {
        return value(expression, null);
    }

    List<FormulaResult.Sum> sums() {
        return sums;
    }

    private BigDecimal value(FormulaExpression expression, FormulaTerm term) {
        return switch (expression) {
            case Constant constant -> constant.value();
            case Variable variable -> FormulaConstants.VARIABLE_WEIGHT.equals(variable.name())
                    ? term.weight() : term.average();
            case Group group -> value(group.inner(), term);
            case Binary binary -> apply(binary, value(binary.left(), term), value(binary.right(), term));
            case Sum sum -> total(sum);
        };
    }

    private static BigDecimal apply(Binary binary, BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return null;
        }
        return switch (binary.operator()) {
            case ADD -> left.add(right);
            case SUBTRACT -> left.subtract(right);
            case MULTIPLY -> left.multiply(right, MATH);
            case DIVIDE -> right.signum() == 0 ? null : left.divide(right, MATH);
        };
    }

    private BigDecimal total(Sum sum) {
        List<FormulaResult.SumValue> values = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (FormulaTerm term : terms) {
            BigDecimal value = value(sum.body(), term);
            values.add(new FormulaResult.SumValue(term.taskType(), term.weight(), term.average(), value));
            total = total == null || value == null ? null : total.add(value);
        }
        sums.add(new FormulaResult.Sum(sum.body().text(), values, total));
        return total;
    }
}
