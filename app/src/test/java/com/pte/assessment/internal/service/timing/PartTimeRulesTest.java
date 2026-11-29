package com.pte.assessment.internal.service.timing;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.ExamDefinitionItem;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.assessment.dto.response.PartTimeFeasibilityResponse;
import com.pte.assessment.internal.exception.ExamDefinitionValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PartTimeRulesTest {

    private static ExamDefinition templateWith(String... sections) {
        ExamDefinition template = new ExamDefinition();
        for (String section : sections) {
            ExamDefinitionItem item = new ExamDefinitionItem();
            item.setSection(section);
            template.addItem(item);
        }
        return template;
    }

    @Test
    void activation_refusesAPartWithQuestionsButNoTime_andNamesIt() {
        ExamDefinition template = templateWith("SPEAKING", "READING", "LISTENING");
        template.setReadingSeconds(1800);

        assertThatThrownBy(() -> PartTimeRules.requireForActivation(template))
                .isInstanceOf(ExamDefinitionValidationException.class)
                .hasMessageContaining("listening")
                .hasMessageNotContaining("reading");
    }

    @Test
    void activation_needsNoTimeForAPartWithoutQuestions_andHasNoUpperBound() {
        ExamDefinition template = templateWith("SPEAKING", "READING");
        template.setReadingSeconds(Integer.MAX_VALUE);

        assertThatCode(() -> PartTimeRules.requireForActivation(template)).doesNotThrowAnyException();
    }

    @Test
    void apply_keepsTheCurrentTimeWhenTheRequestLeavesItOut() {
        ExamDefinition template = templateWith("READING", "LISTENING");
        template.setReadingSeconds(1800);
        template.setListeningSeconds(1900);

        PartTimeRules.apply(template, null, 2000);

        assertThat(template.getReadingSeconds()).isEqualTo(1800);
        assertThat(template.getListeningSeconds()).isEqualTo(2000);
    }

    @Test
    void report_givesReadingAndListeningTheirPartTime_withNoWindowToFit() {
        ExamDefinitionResponse template = new ExamDefinitionResponse(UUID.randomUUID(), "C", 1, "T", "DRAFT", null,
                List.of(), "CUSTOM", null, null, null, null, null, null, null, null, List.of(), List.of(), null,
                1800, null);
        List<PartTimeRange> ranges = List.of(new PartTimeRange(ExamTimePart.READING, 0, 0),
                new PartTimeRange(ExamTimePart.LISTENING, 600, 900));

        List<PartTimeFeasibilityResponse> parts = PartTimeReport.of(ranges, template);

        assertThat(parts.get(0).budgetSeconds()).isEqualTo(1800L);
        assertThat(parts.get(0).minSeconds()).isEqualTo(1800);
        assertThat(parts.get(0).canFitFrame()).isNull();
        assertThat(parts.get(1).budgetSeconds()).isNull();
        assertThat(parts.get(1).maxSeconds()).isEqualTo(900);
    }
}
