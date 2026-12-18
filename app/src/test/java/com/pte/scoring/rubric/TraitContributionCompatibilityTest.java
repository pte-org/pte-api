package com.pte.scoring.rubric;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Examiner receipts are stored as JSON; those saved while traits still had weights must stay readable. */
class TraitContributionCompatibilityTest {

    @Test
    void aContributionSavedWithWeightFieldsStillReads() {
        JsonMapper strict = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

        TraitContribution read = strict.readValue("""
                {"key":"CONTENT","achieved":4,"max":6,"effectiveWeight":6,"weightedContribution":4}""",
                TraitContribution.class);

        assertThat(read).isEqualTo(new TraitContribution("CONTENT", 4, 6));
    }

    @Test
    void aTraceSavedBeforeFormulasStillReadsAndANewOneSurvivesStorage() {
        JsonMapper json = JsonMapper.builder().build();

        ScoreTrace old = json.readValue("""
                {"itemScore":67,"rawPercent":66.67,"gateTriggeredBy":null,"contributions":[]}""", ScoreTrace.class);
        assertThat(old.formula()).isNull();
        assertThat(old.rounding()).isNull();

        ScoreTrace current = new ScoreTrace(40, new java.math.BigDecimal("40"), null,
                java.util.List.of(new TraitContribution("CONTENT", 4, 6)),
                java.util.List.of(com.pte.shared.formula.FormulaBlock.group(
                        com.pte.shared.formula.FormulaBlock.variable("score:CONTENT"))),
                com.pte.shared.formula.ScoreRounding.HALF_DOWN);
        assertThat(json.readValue(json.writeValueAsString(current), ScoreTrace.class)).isEqualTo(current);
    }
}
