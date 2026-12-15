package com.pte.shared.formula;

import java.util.List;
import java.util.stream.Collectors;

/**
 * One block as the editor arranges it. {@code value} is the number, the operator ({@code + - * /}) or the variable
 * name; {@code children} is what was dropped into a {@code ( )} or Σ block. Nothing here is trusted until
 * {@link FormulaParser} has checked it.
 */
public record FormulaBlock(Type type, String value, List<FormulaBlock> children) {

    public enum Type {
        NUMBER, OPERATOR, VARIABLE, GROUP, SUM
    }

    /** The blocks as one line, for showing a stored formula; it does not check them. */
    public static String text(List<FormulaBlock> blocks) {
        return blocks.stream().map(FormulaBlock::text).collect(Collectors.joining(" "));
    }

    private static String text(FormulaBlock block) {
        return switch (block.type()) {
            case GROUP -> "(" + text(block.children()) + ")";
            case SUM -> "SUM(" + text(block.children()) + ")";
            case NUMBER, OPERATOR, VARIABLE -> block.value();
        };
    }

    public static FormulaBlock number(String value) {
        return new FormulaBlock(Type.NUMBER, value, null);
    }

    public static FormulaBlock operator(String symbol) {
        return new FormulaBlock(Type.OPERATOR, symbol, null);
    }

    public static FormulaBlock variable(String name) {
        return new FormulaBlock(Type.VARIABLE, name, null);
    }

    public static FormulaBlock group(FormulaBlock... children) {
        return new FormulaBlock(Type.GROUP, null, List.of(children));
    }

    public static FormulaBlock sum(FormulaBlock... children) {
        return new FormulaBlock(Type.SUM, null, List.of(children));
    }
}
