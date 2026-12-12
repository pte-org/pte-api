package com.pte.reporting.internal.formula;

import java.math.BigDecimal;

/**
 * The parsed formula. Brackets the author placed are kept as {@link Group}, so {@link #text()} reads back exactly as
 * arranged and needs no precedence rules of its own.
 */
sealed interface FormulaExpression {

    String text();

    record Constant(BigDecimal value) implements FormulaExpression {
        @Override
        public String text() {
            return value.stripTrailingZeros().toPlainString();
        }
    }

    record Variable(boolean isWeight) implements FormulaExpression {
        @Override
        public String text() {
            return isWeight ? FormulaConstants.VARIABLE_WEIGHT : FormulaConstants.VARIABLE_AVERAGE;
        }
    }

    record Binary(Operator operator, FormulaExpression left, FormulaExpression right) implements FormulaExpression {
        @Override
        public String text() {
            return left.text() + " " + operator.symbol() + " " + right.text();
        }
    }

    record Group(FormulaExpression inner) implements FormulaExpression {
        @Override
        public String text() {
            return "(" + inner.text() + ")";
        }
    }

    record Sum(FormulaExpression body) implements FormulaExpression {
        @Override
        public String text() {
            return "SUM(" + body.text() + ")";
        }
    }

    enum Operator {
        ADD("+", 1), SUBTRACT("-", 1), MULTIPLY("*", 2), DIVIDE("/", 2);

        private final String symbol;
        private final int precedence;

        Operator(String symbol, int precedence) {
            this.symbol = symbol;
            this.precedence = precedence;
        }

        String symbol() {
            return symbol;
        }

        int precedence() {
            return precedence;
        }

        static Operator of(String symbol) {
            for (Operator operator : values()) {
                if (operator.symbol.equals(symbol)) {
                    return operator;
                }
            }
            return null;
        }
    }
}
