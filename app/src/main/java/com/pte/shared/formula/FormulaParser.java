package com.pte.shared.formula;

import com.pte.shared.formula.FormulaExpression.Binary;
import com.pte.shared.formula.FormulaExpression.Constant;
import com.pte.shared.formula.FormulaExpression.Group;
import com.pte.shared.formula.FormulaExpression.Operator;
import com.pte.shared.formula.FormulaExpression.Sum;
import com.pte.shared.formula.FormulaExpression.Variable;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Turns blocks into an expression and collects every problem on the way: a block that is not what it claims, two
 * operands or two operators in a row, a name the {@link FormulaVocabulary} does not have, a term variable outside Σ,
 * Σ inside Σ or where it is not offered, and the size limits. Only the syntax is judged, not what the result can be.
 */
public final class FormulaParser {

    private final FormulaVocabulary vocabulary;
    private final List<FormulaError> errors = new ArrayList<>();
    private int blocksSeen;
    private boolean tooManyReported;

    /** One parser reads one formula. */
    public FormulaParser(FormulaVocabulary vocabulary) {
        this.vocabulary = vocabulary;
    }

    /** {@code null} when anything is wrong; {@link #errors()} then says what. */
    public FormulaExpression parse(List<FormulaBlock> blocks) {
        FormulaExpression expression = sequence(blocks, "", 0, false);
        return errors.isEmpty() ? expression : null;
    }

    public List<FormulaError> errors() {
        return List.copyOf(errors);
    }

    /** One level: operand (operator operand)*. */
    private FormulaExpression sequence(List<FormulaBlock> blocks, String path, int depth, boolean insideSum) {
        if (blocks == null || blocks.isEmpty()) {
            errors.add(new FormulaError(path, FormulaSyntaxConstants.FORMULA_EMPTY));
            return null;
        }
        Deque<FormulaExpression> operands = new ArrayDeque<>();
        Deque<Operator> operators = new ArrayDeque<>();
        boolean operandExpected = true;
        for (int index = 0; index < blocks.size(); index++) {
            if (++blocksSeen > FormulaSyntaxConstants.MAX_BLOCKS) {
                reportTooMany();
                return null;
            }
            String at = path.isEmpty() ? String.valueOf(index) : path + "." + index;
            FormulaBlock block = blocks.get(index);
            if (block == null || block.type() == null) {
                errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
                return null;
            }
            boolean isOperator = block.type() == FormulaBlock.Type.OPERATOR;
            if (isOperator == operandExpected) {
                errors.add(new FormulaError(at, operandExpected ? FormulaSyntaxConstants.FORMULA_OPERAND_EXPECTED
                        : FormulaSyntaxConstants.FORMULA_OPERATOR_EXPECTED));
                return null;
            }
            if (isOperator) {
                Operator operator = Operator.of(block.value());
                if (operator == null || block.children() != null) {
                    errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
                    return null;
                }
                // Same or higher precedence on the left binds first, which makes - and / left-associative.
                while (!operators.isEmpty() && operators.peek().precedence() >= operator.precedence()) {
                    reduce(operands, operators);
                }
                operators.push(operator);
            } else {
                operands.push(operand(block, at, depth, insideSum));
            }
            operandExpected = isOperator;
        }
        if (operandExpected) {
            errors.add(new FormulaError(path.isEmpty() ? String.valueOf(blocks.size() - 1)
                    : path + "." + (blocks.size() - 1), FormulaSyntaxConstants.FORMULA_OPERAND_EXPECTED));
            return null;
        }
        while (!operators.isEmpty()) {
            reduce(operands, operators);
        }
        return operands.pop();
    }

    private static void reduce(Deque<FormulaExpression> operands, Deque<Operator> operators) {
        FormulaExpression right = operands.pop();
        FormulaExpression left = operands.pop();
        operands.push(new Binary(operators.pop(), left, right));
    }

    /** A broken operand is replaced by a zero so the rest of the level is still checked; its error is kept. */
    private FormulaExpression operand(FormulaBlock block, String at, int depth, boolean insideSum) {
        FormulaExpression result = switch (block.type()) {
            case NUMBER -> number(block, at);
            case VARIABLE -> variable(block, at, insideSum);
            case GROUP, SUM -> container(block, at, depth, insideSum);
            case OPERATOR -> throw new IllegalStateException("operators are not operands");
        };
        return result == null ? new Constant(BigDecimal.ZERO) : result;
    }

    private FormulaExpression number(FormulaBlock block, String at) {
        BigDecimal value = block.children() == null ? parseNumber(block.value()) : null;
        if (value == null) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_NUMBER_INVALID));
            return null;
        }
        return new Constant(value);
    }

    private static BigDecimal parseNumber(String text) {
        // Plain digits only: no sign, no exponent, so the size of a number is bounded by its length.
        if (text == null || text.length() > FormulaSyntaxConstants.MAX_NUMBER_LENGTH || !text.matches("\\d+(\\.\\d+)?")) {
            return null;
        }
        BigDecimal value = new BigDecimal(text).stripTrailingZeros();
        boolean tooLong = value.precision() - value.scale() > FormulaSyntaxConstants.MAX_INTEGER_DIGITS
                || value.scale() > FormulaSyntaxConstants.MAX_DECIMALS;
        return tooLong ? null : value;
    }

    private FormulaExpression variable(FormulaBlock block, String at, boolean insideSum) {
        if (block.children() != null || !vocabulary.knows(block.value())) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
            return null;
        }
        if (vocabulary.sumAllowed() && !insideSum) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_VARIABLE_OUTSIDE_SUM));
            return null;
        }
        return new Variable(block.value());
    }

    private FormulaExpression container(FormulaBlock block, String at, int depth, boolean insideSum) {
        boolean isSum = block.type() == FormulaBlock.Type.SUM;
        if (block.value() != null || isSum && !vocabulary.sumAllowed()) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
            return null;
        }
        if (isSum && insideSum) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_NESTED_SUM));
            return null;
        }
        if (depth >= FormulaSyntaxConstants.MAX_DEPTH) {
            errors.add(new FormulaError(at, FormulaSyntaxConstants.FORMULA_TOO_DEEP));
            return null;
        }
        FormulaExpression inner = sequence(block.children(), at, depth + 1, insideSum || isSum);
        if (inner == null) {
            return null;
        }
        return isSum ? new Sum(inner) : new Group(inner);
    }

    private void reportTooMany() {
        if (!tooManyReported) {
            errors.add(new FormulaError("", FormulaSyntaxConstants.FORMULA_TOO_MANY_BLOCKS));
            tooManyReported = true;
        }
    }
}
