package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.dto.ObjectiveRuleResponse;
import com.pte.scoring.internal.rubric.objective.ObjectiveRuleResponses;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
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
        String json = withRule(MCM, rule -> rule.put("credit", "PARTIAL").put("wrongPenalty", 0));

        EffectiveRubric rubric = effective(json, MCM);
        assertThat(rubric.objectivePolicy().wrongPenalty()).isZero();
        ObjectiveRuleResponse response = ObjectiveRuleResponses.of(rubric);
        assertThat(response.code()).isEqualTo("CHOICES");
        assertThat(response.editableFields()).containsExactly("credit", "wrongPenalty");
        assertThat(response.descriptionVi()).contains("không bị trừ");
        assertThat(response.pearsonDefault()).isFalse();
        // Only what differs from the default is written back.
        String written = CODEC.encode(CODEC.decode(json));
        assertThat(JSON.readTree(written).get("taskTypes").get(MCM).get("objectiveRule").toString())
                .isEqualTo("{\"wrongPenalty\":0}");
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
        rejects(withRule("DESCRIBE_IMAGE", rule -> rule.put("wrongPenalty", 0)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
    }

    @Test
    void aChoiceOutsideTheFamilyOrAPenaltyOutOfRangeIsRejected() {
        rejects(withRule(MCM, rule -> rule.put("orderUnit", "POSITIONS")),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule("MC_READING_SINGLE", rule -> rule.put("credit", "ALL_OR_NOTHING")),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
        rejects(withRule(MCM, rule -> rule.put("wrongPenalty", ObjectiveRuleConstants.MAX_WRONG_PENALTY + 1)),
                ObjectiveRuleConstants.RUBRIC_OBJECTIVE_RULE_INVALID);
    }

    @Test
    void anUnknownKeyOrAWrongTypeIsMalformed() {
        rejects(withRule(MCM, rule -> rule.put("bonus", 1)), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("wrongPenalty", "1")), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(withRule(MCM, rule -> rule.put("credit", "SOME")), RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
        rejects(editTask(MCM, task -> task.put(ObjectiveRuleConstants.PARAM_OBJECTIVE_RULE, "PARTIAL")),
                RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }

    @Test
    void eachFamilyAcceptsItsOwnChoices() {
        assertThat(effective(withRule("RE_ORDER_PARAGRAPHS", rule -> rule.put("orderUnit", "POSITIONS")),
                "RE_ORDER_PARAGRAPHS").objectivePolicy().orderUnit()).isEqualTo(ObjectiveRulePolicy.OrderUnit.POSITIONS);
        assertThat(effective(withRule("FILL_IN_THE_BLANKS_TYPE_IN", rule -> rule.put("caseSensitive", true)),
                "FILL_IN_THE_BLANKS_TYPE_IN").objectivePolicy().caseSensitive()).isTrue();
        assertThat(effective(withRule("WRITE_FROM_DICTATION", rule -> rule.put("wordOrder", "ANY_ORDER")),
                "WRITE_FROM_DICTATION").objectivePolicy().wordOrder()).isEqualTo(ObjectiveRulePolicy.WordOrder.ANY_ORDER);
    }
}
