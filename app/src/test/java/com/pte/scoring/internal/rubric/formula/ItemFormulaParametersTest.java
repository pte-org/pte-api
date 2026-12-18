package com.pte.scoring.internal.rubric.formula;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckRequest;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckResponse;
import com.pte.scoring.internal.rubric.service.RubricParametersValidator;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.FormulaError;
import com.pte.shared.formula.FormulaSyntaxConstants;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.JSON;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.assertRubricVersionError;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.defaultsJson;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.editTask;
import static com.pte.shared.formula.FormulaBlock.group;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** An item formula in stored parameters: how it is written, what the write path refuses and what the check reports. */
class ItemFormulaParametersTest {

    private static final String DI = "DESCRIBE_IMAGE";

    private final RubricParametersValidator validator = new RubricParametersValidator(CATALOG, CODEC);
    private final ItemFormulaCheckService checks = new ItemFormulaCheckService(CATALOG, CODEC);

    /** Content out of its maximum, as a percentage. */
    private static final List<FormulaBlock> CONTENT_ONLY = List.of(variable("score:CONTENT"), operator("/"),
            group(variable("max:CONTENT")), operator("*"), number("100"));

    private static String withFormula(String taskType, List<FormulaBlock> blocks) {
        return editTask(taskType, task -> ItemFormulaJson.encode(
                task.putArray(RubricConstants.PARAM_ITEM_FORMULA), blocks));
    }

    private void assertRefused(String parameters, String code) {
        assertRubricVersionError(() -> validator.validate(parameters, RubricConstants.CATALOG_VERSION),
                BAD_REQUEST, code);
    }

    @Test
    void aFormulaAndItsRoundingSurviveStorage() {
        String parameters = editTask(DI, task -> {
            ItemFormulaJson.encode(task.putArray(RubricConstants.PARAM_ITEM_FORMULA), CONTENT_ONLY);
            task.put(RubricConstants.PARAM_ITEM_ROUNDING, "HALF_DOWN");
        });

        var stored = validator.validate(parameters, RubricConstants.CATALOG_VERSION);

        RubricParameters task = stored.taskTypes().get(DI);
        assertThat(task.itemFormula()).isEqualTo(CONTENT_ONLY);
        assertThat(task.itemRounding()).isEqualTo(ScoreRounding.HALF_DOWN);
        assertThat(JSON.readTree(CODEC.encode(stored))).isEqualTo(JSON.readTree(parameters));
    }

    @Test
    void theDefaultsAreNotWritten() {
        assertThat(defaultsJson()).doesNotContain(RubricConstants.PARAM_ITEM_FORMULA,
                RubricConstants.PARAM_ITEM_ROUNDING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"itemRounding\":\"UP\"}", "{\"itemRounding\":1}", "{\"itemFormula\":{}}",
            "{\"itemFormula\":[null]}", "{\"itemFormula\":[{\"type\":\"POWER\"}]}",
            "{\"itemFormula\":[{\"type\":\"NUMBER\",\"value\":2}]}",
            "{\"itemFormula\":[{\"type\":\"NUMBER\",\"value\":\"2\",\"weight\":1}]}"})
    void aMalformedFormulaOrRoundingIsNotRead(String entry) {
        String parameters = editTask(DI, task -> task.setAll((ObjectNode) JSON.readTree(entry)));
        assertRefused(parameters, RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }

    @Test
    void aNameTheTaskTypeDoesNotHaveIsRefused() {
        assertRefused(withFormula(DI, List.of(variable("score:GRAMMAR"))), RubricConstants.ITEM_FORMULA_INVALID);
        assertRefused(withFormula(DI, List.of()), RubricConstants.ITEM_FORMULA_INVALID);
    }

    @Test
    void aFormulaThatCanDivideByZeroIsRefusedWithAnExample() {
        String parameters = withFormula(DI, List.of(number("1"), operator("/"),
                group(variable("max:PRONUNCIATION"), operator("-"), variable("score:PRONUNCIATION"))));

        assertThatThrownBy(() -> validator.validate(parameters, RubricConstants.CATALOG_VERSION))
                .isInstanceOfSatisfying(RubricVersionException.class, error -> {
                    assertThat(error.getCode()).isEqualTo(RubricConstants.ITEM_FORMULA_DIVIDE_BY_ZERO);
                    var refusal = (ItemFormulaCheck.Refusal) error.getData();
                    assertThat(refusal.taskType()).isEqualTo(DI);
                    assertThat(refusal.violations()).first()
                            .satisfies(violation -> assertThat(violation.traitScores()).containsEntry(
                                    "PRONUNCIATION", 5));
                });
    }

    @Test
    void aFormulaThatCanLeaveTheRangeIsRefused() {
        assertRefused(withFormula(DI, List.of(variable("score:CONTENT"), operator("*"), number("17"))),
                RubricConstants.ITEM_FORMULA_OUT_OF_RANGE);
        assertRefused(withFormula(DI, List.of(variable("score:CONTENT"), operator("-"), number("2"))),
                RubricConstants.ITEM_FORMULA_OUT_OF_RANGE);
    }

    /** 16 × Content stays within 100 while Content's maximum is 6, and not once it has a seventh level. */
    @Test
    void raisingAMaximumChecksTheFormulaAgain() {
        List<FormulaBlock> sixteenfold = List.of(variable("score:CONTENT"), operator("*"), number("16"));
        validator.validate(withFormula(DI, sixteenfold), RubricConstants.CATALOG_VERSION);

        String raised = editTask(DI, task -> {
            ItemFormulaJson.encode(task.putArray(RubricConstants.PARAM_ITEM_FORMULA), sixteenfold);
            var texts = task.putObject(RubricConstants.PARAM_LEVEL_TEXTS).putArray("CONTENT");
            for (int level = 0; level <= 7; level++) {
                texts.add("level " + level);
            }
            ((ObjectNode) task.get(RubricConstants.PARAM_TRAIT_SCALES)).put("CONTENT", 7);
        });

        assertRefused(raised, RubricConstants.ITEM_FORMULA_OUT_OF_RANGE);
    }

    @Test
    void anAnswerKeyTaskHasNoFormulaOrRounding() {
        assertRefused(withFormula("MC_READING_SINGLE", List.of(number("1"))),
                RubricConstants.ITEM_FORMULA_NOT_ALLOWED);
        assertRefused(editTask("MC_READING_SINGLE",
                        task -> task.put(RubricConstants.PARAM_ITEM_ROUNDING, "HALF_DOWN")),
                RubricConstants.ITEM_FORMULA_NOT_ALLOWED);
    }

    private ItemFormulaCheckResponse check(String taskType, List<FormulaBlock> blocks) {
        return checks.check(new ItemFormulaCheckRequest(taskType, blocks, taskEntry(taskType)));
    }

    private static JsonNode taskEntry(String taskType) {
        return JSON.readTree(defaultsJson()).get(RubricConstants.PARAM_TASK_TYPES).get(taskType);
    }

    @Test
    void theCheckReportsTheRangeAndTheText() {
        ItemFormulaCheckResponse result = check(DI, CONTENT_ONLY);

        assertThat(result.valid()).isTrue();
        // Content gates the item, so a Content of 0 is never worked out.
        assertThat(result.minValue()).isEqualByComparingTo(BigDecimal.valueOf(100).divide(BigDecimal.valueOf(6),
                java.math.MathContext.DECIMAL64));
        assertThat(result.maxValue()).isEqualByComparingTo("100");
        assertThat(result.expression()).isEqualTo("score:CONTENT / (max:CONTENT) * 100");
    }

    /** Read Aloud tries every passage of 1 to 150 words; the check must stay quick enough to run while typing. */
    @Test
    void theCheckCoversEveryPassageLength() {
        ItemFormulaCheckResponse result = check("READ_ALOUD",
                List.of(variable("score:CONTENT"), operator("/"), number("1.5")));

        assertThat(result.valid()).isTrue();
        assertThat(result.maxValue()).isEqualByComparingTo("100");
        assertThat(check("READ_ALOUD", null).valid()).isTrue();
    }

    @Test
    void theCheckNamesTheBlockThatIsWrong() {
        ItemFormulaCheckResponse result = check(DI, List.of(number("1"), number("2")));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).containsExactly(
                new FormulaError("1", FormulaSyntaxConstants.FORMULA_OPERATOR_EXPECTED));
        assertThat(result.minValue()).isNull();
    }

    @Test
    void theCheckScoresASampleOfAnUnsavedFormula() {
        assertThat(sample(CONTENT_ONLY, Map.of("CONTENT", 3, "PRONUNCIATION", 5, "ORAL_FLUENCY", 5)))
                .isEqualTo(new ItemFormulaCheckResponse.SampleScore(50, null));
        assertThat(sample(CONTENT_ONLY, Map.of("CONTENT", 0, "PRONUNCIATION", 5, "ORAL_FLUENCY", 5)))
                .isEqualTo(new ItemFormulaCheckResponse.SampleScore(0, "CONTENT"));
        // Points the task type cannot have give no score rather than an error.
        assertThat(sample(CONTENT_ONLY, Map.of("CONTENT", 3))).isNull();
    }

    private ItemFormulaCheckResponse.SampleScore sample(List<FormulaBlock> blocks, Map<String, Integer> scores) {
        return checks.check(new ItemFormulaCheckRequest(DI, blocks, taskEntry(DI),
                new ItemFormulaCheckRequest.Sample(scores, null))).sample();
    }

    @Test
    void theCheckIsOnlyForTraitScoredTaskTypes() {
        assertRubricVersionError(() -> check("MC_READING_SINGLE", null), BAD_REQUEST,
                RubricConstants.ITEM_FORMULA_NOT_ALLOWED);
        assertRubricVersionError(() -> checks.check(new ItemFormulaCheckRequest("NOPE", null, taskEntry(DI))),
                NOT_FOUND, RubricConstants.RUBRIC_TASK_TYPE_UNKNOWN);
    }
}
