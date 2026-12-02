package com.pte.reporting.internal.service.explain;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.reporting.internal.dto.request.ScoreSimulationRequest;
import com.pte.reporting.internal.dto.response.ScoreSimulationResponse;
import com.pte.reporting.internal.dto.response.SkillExplanationResponse;
import com.pte.reporting.internal.exception.SimulationTemplateNotFoundException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ScoreSimulationServiceTest {

    private static final UUID TEMPLATE_ID = UUID.randomUUID();
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final ExamDefinitionService templates = mock(ExamDefinitionService.class);
    private final ScoreSimulationService service = new ScoreSimulationService(templates);

    /** Weights: overall, speaking, writing, reading, listening. */
    private static final List<ExamDefinitionItemResponse> ITEMS = List.of(
            item("WRITE_ESSAY", 4, 0, 10, 0, 0),
            item("READ_ALOUD", 3, 8, 0, 5, 0),
            item("FILL_IN_THE_BLANKS_DROPDOWN", 2, 0, 0, 6, 0),
            item("WRITE_FROM_DICTATION", 3, 0, 3, 0, 7));

    @Test
    void turnsTaskTypeAveragesIntoSkillAndOverallScoresWithTheActiveTemplate() {
        when(templates.getActive()).thenReturn(new ExamDefinitionResponse(TEMPLATE_ID, "PTE", 2, "PTE standard",
                "ACTIVE", ITEMS));

        ScoreSimulationResponse result = service.simulate(new ScoreSimulationRequest(null, Map.of(
                "WRITE_ESSAY", BigDecimal.valueOf(50), "READ_ALOUD", BigDecimal.valueOf(80),
                "FILL_IN_THE_BLANKS_DROPDOWN", BigDecimal.valueOf(100))));

        assertThat(result.templateName()).isEqualTo("PTE standard");
        assertThat(skill(result, "WRITING").score()).isEqualTo(50);
        assertThat(skill(result, "SPEAKING").score()).isEqualTo(74);
        SkillExplanationResponse reading = skill(result, "READING");
        assertThat(reading.weightedSum()).isEqualByComparingTo("10");
        assertThat(reading.totalWeight()).isEqualByComparingTo("11");
        assertThat(reading.score()).isEqualTo(83);
        // Write from Dictation has no average: it is left out, so Listening has nothing to score.
        SkillExplanationResponse listening = skill(result, "LISTENING");
        assertThat(listening.sufficientData()).isFalse();
        assertThat(listening.score()).isNull();
        assertThat(result.overall().totalWeight()).isEqualByComparingTo("9");
        assertThat(result.overall().score()).isEqualTo(67);
        assertThat(result.overall().terms()).filteredOn(term -> term.excluded()).hasSize(1);
    }

    @Test
    void givesNoOverallWhenTheTemplateDoesNotWeighAllFourSkills() {
        when(templates.getByPublicId(TEMPLATE_ID)).thenReturn(new ExamDefinitionResponse(TEMPLATE_ID, "W", 1, "Writing",
                "ACTIVE", List.of(item("WRITE_ESSAY", 1, 0, 1, 0, 0))));

        ScoreSimulationResponse result = service.simulate(new ScoreSimulationRequest(TEMPLATE_ID,
                Map.of("WRITE_ESSAY", BigDecimal.valueOf(75))));

        assertThat(result.skills()).extracting(SkillExplanationResponse::skill).containsExactly("WRITING");
        assertThat(result.skills().getFirst().score()).isEqualTo(70);
        assertThat(result.overall()).isNull();
    }

    @Test
    void hidesAHostTemplate() {
        when(templates.getByPublicId(TEMPLATE_ID)).thenReturn(new ExamDefinitionResponse(TEMPLATE_ID, "H", 1, "Host",
                "ACTIVE", null, ITEMS, "CUSTOM", UUID.randomUUID(), null, null, null, null, null, null, null, null));

        assertThatThrownBy(() -> service.simulate(new ScoreSimulationRequest(TEMPLATE_ID, Map.of())))
                .isInstanceOf(SimulationTemplateNotFoundException.class);
    }

    private static SkillExplanationResponse skill(ScoreSimulationResponse result, String name) {
        return result.skills().stream().filter(skill -> skill.skill().equals(name)).findFirst().orElseThrow();
    }

    private static ExamDefinitionItemResponse item(String taskType, int overall, int speaking, int writing,
            int reading, int listening) {
        return new ExamDefinitionItemResponse(taskType, "WRITING", 0, 1, 1, 0, 0, "AI_TEXT", BigDecimal.valueOf(overall),
                weight(speaking), weight(writing), weight(reading), weight(listening));
    }

    private static BigDecimal weight(int value) {
        return value == 0 ? ZERO : BigDecimal.valueOf(value);
    }
}
