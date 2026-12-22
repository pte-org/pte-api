package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.dto.ObjectiveRuleResponse;
import com.pte.scoring.internal.rubric.objective.ObjectiveRuleResponses;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.node.ObjectNode;

import java.util.function.Consumer;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.JSON;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.assertRubricVersionError;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.editTask;
import static org.assertj.core.api.Assertions.assertThat;

/** A version's answer-key rule policy: stored, validated, read back and described. */
class ObjectiveRuleParametersTest {

    private static final String MCM = "MC_READING_MULTIPLE";
    private static final int CATALOG_VERSION = RubricConstants.CATALOG_VERSION;

    private final RubricParametersValidator validator = new RubricParametersValidator(CATALOG, CODEC);

    private static String withRule(String taskType, Consumer<ObjectNode> rule) {
        return editTask(taskType, task -> rule.accept(task.putObject(ObjectiveRuleConstants.PARAM_OBJECTIVE_RULE)));
    }

    private EffectiveRubric effective(String json, String taskType) {
        StoredRubricParameters stored = validator.validate(json, CATALOG_VERSION);
        return new EffectiveRubric(CATALOG.find(taskType).orElseThrow(), stored.taskTypes().get(taskType));
    }

    private void rejects(String json, String code) {
        assertRubricVersionError(() -> validator.validate(json, CATALOG_VERSION), HttpStatus.BAD_REQUEST, code);
    }

    @Test
    void aVersionWithoutAPolicyScoresWithTheDefault() {
        EffectiveRubric rubric = effective(RubricVersionFixtures.defaultsJson(), MCM);
        assertThat(rubric.objectivePolicy()).isEqualTo(ObjectiveRulePolicy.DEFAULT);
        assertThat(ObjectiveRuleResponses.of(rubric).pearsonDefault()).isTrue();
    }

    @Test
    void aChangedPolicyIsStoredReadBackAndDescribed() {
        String json = withRule(MCM, rule -> rule.put("credit", "PARTIAL").put("rightPoints", 80.5).put("wrongPoints", 0));

        EffectiveRubric rubric = effective(json, MCM);
        assertThat(rubric.objectivePolicy().rightPoints()).isEqualByComparingTo("80.5");
        assertThat(rubric.objectivePolicy().wrongPoints()).isZero();
        ObjectiveRuleResponse response = ObjectiveRuleResponses.of(rubric);
        assertThat(response.code()).isEqualTo("CHOICES");
        assertThat(response.editableFields()).containsExactly("credit", "rightPoints", "wrongPoints", "rounding");
        assertThat(response.rounding()).isEqualTo("HALF_UP");
        assertThat(response.rightPoints()).isEqualByComparingTo("80.5");
        assertThat(response.descriptionVi()).contains("không bị trừ");
        assertThat(response.pearsonDefault()).isFalse();
        // Only what differs from the default is written back.
        String written = CODEC.encode(CODEC.decode(json));
        assertThat(JSON.readTree(written).get("taskTypes").get(MCM).get("objectiveRule").toString())
                .isEqualTo("{\"rightPoints\":80.5,\"wrongPoints\":0}");
    }

    @Test
    void halfDownRoundingIsStoredForEveryFamilyThatGivesPartOfAnItem() {
        for (String type : new String[] {MCM, "MC_LISTENING_MULTIPLE", "HIGHLIGHT_INCORRECT_WORDS", "RE_ORDER_PARAGRAPHS",
                "FILL_IN_THE_BLANKS_DRAG_AND_DROP", "FILL_IN_THE_BLANKS_DROPDOWN", "FILL_IN_THE_BLANKS_TYPE_IN",
                "WRITE_FROM_DICTATION"}) {
            String json = withRule(type, rule -> rule.put("rounding", "HALF_DOWN"));
            assertThat(effective(json, type).objectivePolicy().rounding()).as(type).isEqualTo(ScoreRounding.HALF_DOWN);
            assertThat(ObjectiveRuleResponses.of(effective(json, type)).descriptionVi()).as(type)
                    .endsWith("; làm tròn nửa xuống.");
            String written = CODEC.encode(CODEC.decode(json));
            assertThat(JSON.readTree(written).get("taskTypes").get(type).get("objectiveRule").toString()).as(type)
                    .isEqualTo("{\"rounding\":\"HALF_DOWN\"}");
        }
        for (String type : new String[] {"MC_READING_SINGLE", "MC_LISTENING_SINGLE", "HIGHLIGHT_CORRECT_SUMMARY",
                "SELECT_MISSING_WORD"}) {
            rejects(withRule(type, rule -> rule.put("rounding", "HALF_DOWN")),
                    ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        }
        rejects(withRule(MCM, rule -> rule.put("rounding", "HALF_EVEN")), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("rounding", 1)), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }

    @Test
    void anOlderPenaltyIsReadAsPointsAndWrittenBackUnderTheNewKey() {
        String json = withRule(MCM, rule -> rule.put("wrongPenalty", 2));

        EffectiveRubric rubric = effective(json, MCM);
        assertThat(rubric.objectivePolicy().wrongPoints()).isEqualByComparingTo("200");
        assertThat(rubric.objectivePolicy().choices(2, 1, 3)).isZero(); // as before: 2 - 2 x 1
        String written = CODEC.encode(CODEC.decode(json));
        assertThat(JSON.readTree(written).get("taskTypes").get(MCM).get("objectiveRule").toString())
                .isEqualTo("{\"wrongPoints\":200}");
        // The old default penalty of one right choice is the default of 100 points: nothing to write.
        String defaultPenalty = CODEC.encode(CODEC.decode(withRule(MCM, rule -> rule.put("wrongPenalty", 1))));
        assertThat(JSON.readTree(defaultPenalty).get("taskTypes").get(MCM).get("objectiveRule").toString())
                .isEqualTo("{}");
    }

    @Test
    void singleChoiceScoresAreStoredAndAWrongAboveRightIsRejected() {
        String json = withRule("MC_READING_SINGLE", rule -> rule.put("rightScore", 90).put("wrongScore", 10));
        EffectiveRubric rubric = effective(json, "MC_READING_SINGLE");
        assertThat(rubric.objectivePolicy().rightScore()).isEqualTo(90);
        assertThat(ObjectiveRuleResponses.of(rubric).editableFields()).containsExactly("rightScore", "wrongScore");
        rejects(withRule("MC_READING_SINGLE", rule -> rule.put("rightScore", 40).put("wrongScore", 50)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule(MCM, rule -> rule.put("rightScore", 90)), ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
    }

    @Test
    void aPolicyOnATaskTypeScoredByTraitsIsRejected() {
        rejects(withRule("DESCRIBE_IMAGE", rule -> rule.put("wrongPoints", 0)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
    }

    @Test
    void aChoiceOutsideTheFamilyOrPointsOutOfRangeAreRejected() {
        rejects(withRule(MCM, rule -> rule.put("caseSensitive", true)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule("RE_ORDER_PARAGRAPHS", rule -> rule.put("credit", "ALL_OR_NOTHING")),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule("WRITE_FROM_DICTATION", rule -> rule.put("rightPoints", 120)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule("MC_READING_SINGLE", rule -> rule.put("credit", "ALL_OR_NOTHING")),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule(MCM, rule -> rule.put("rightPoints", 100.01)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule(MCM, rule -> rule.put("wrongPoints", -1)), ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule(MCM, rule -> rule.put("wrongPoints", 0.125)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
    }

    @Test
    void anUnknownKeyOrAWrongTypeIsMalformed() {
        rejects(withRule(MCM, rule -> rule.put("bonus", 1)), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("wrongPoints", "1")), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("wrongPenalty", 1.5)), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("credit", "SOME")), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        // The paragraph-order unit was taken out: a version that still stores it no longer reads.
        rejects(withRule("RE_ORDER_PARAGRAPHS", rule -> rule.put("orderUnit", "ADJACENT_PAIRS")),
                RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(editTask(MCM, task -> task.put(ObjectiveRuleConstants.PARAM_OBJECTIVE_RULE, "PARTIAL")),
                RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }

    @Test
    void eachFamilyAcceptsItsOwnChoices() {
        for (String type : new String[] {"RE_ORDER_PARAGRAPHS", "FILL_IN_THE_BLANKS_DRAG_AND_DROP",
                "FILL_IN_THE_BLANKS_DROPDOWN", "FILL_IN_THE_BLANKS_TYPE_IN", "WRITE_FROM_DICTATION"}) {
            assertThat(effective(withRule(type, rule -> rule.put("rightPoints", 80.5)), type).objectivePolicy()
                    .rightPoints()).as(type).isEqualByComparingTo("80.5");
        }
        assertThat(effective(withRule("FILL_IN_THE_BLANKS_TYPE_IN", rule -> rule.put("caseSensitive", true)),
                "FILL_IN_THE_BLANKS_TYPE_IN").objectivePolicy().caseSensitive()).isTrue();
        assertThat(effective(withRule("WRITE_FROM_DICTATION", rule -> rule.put("wordOrder", "ANY_ORDER")),
                "WRITE_FROM_DICTATION").objectivePolicy().wordOrder()).isEqualTo(ObjectiveRulePolicy.WordOrder.ANY_ORDER);
    }
}
