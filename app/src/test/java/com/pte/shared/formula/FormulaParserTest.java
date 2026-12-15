package com.pte.shared.formula;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.pte.shared.formula.FormulaBlock.group;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.sum;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;

/** A vocabulary without Σ, as an item score formula uses it; the skill formula's is covered by its compiler. */
class FormulaParserTest {

    private static final FormulaVocabulary FLAT =
            new FormulaVocabulary(Set.of("score:CONTENT", "max:CONTENT"), false);

    private static List<FormulaError> errors(FormulaBlock... blocks) {
        FormulaParser parser = new FormulaParser(FLAT);
        parser.parse(List.of(blocks));
        return parser.errors();
    }

    @Test
    void itsVariablesStandAnywhere() {
        FormulaParser parser = new FormulaParser(FLAT);
        FormulaExpression expression = parser.parse(List.of(variable("score:CONTENT"), operator("/"),
                group(variable("max:CONTENT"))));
        assertThat(parser.errors()).isEmpty();
        assertThat(expression.text()).isEqualTo("score:CONTENT / (max:CONTENT)");
    }

    @Test
    void aNameOutsideTheVocabularyIsRejected() {
        for (FormulaBlock unknown : List.of(variable("score:FORM"), variable("w"), variable(null))) {
            assertThat(errors(number("1"), operator("+"), unknown))
                    .containsExactly(new FormulaError("2", FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
        }
    }

    @Test
    void sigmaIsRejectedWhereItIsNotOffered() {
        assertThat(errors(sum(number("1"))))
                .containsExactly(new FormulaError("0", FormulaSyntaxConstants.FORMULA_BLOCK_INVALID));
    }
}
