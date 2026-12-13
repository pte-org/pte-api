package com.pte.scoring.internal.service.review;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.attempt.AttemptService;
import com.pte.attempt.dto.response.AttemptScoreContextView;
import com.pte.scoring.domain.AiEvaluation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnswerSkillLookupTest {

    private final AttemptService attempts = mock(AttemptService.class);
    private final ExamDefinitionService templates = mock(ExamDefinitionService.class);
    private final AnswerSkillLookup lookup = new AnswerSkillLookup(attempts, templates);

    @Test
    void aTaskTypeCountsTowardsEverySkillTheExamTemplateWeightsItFor() {
        UUID attemptId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        when(attempts.getScoreContext(attemptId))
                .thenReturn(new AttemptScoreContextView(templateId, 1, Set.of(), Map.of()));
        ExamDefinitionItemResponse summary = item("SUMMARIZE_WRITTEN_TEXT", "0", "28", "25", null);
        ExamDefinitionItemResponse introduction = item("PERSONAL_INTRODUCTION", "0", "0", "0", "0");
        ExamDefinitionResponse template = mock(ExamDefinitionResponse.class);
        when(template.items()).thenReturn(List.of(summary, introduction));
        when(templates.getByPublicIds(Set.of(templateId))).thenReturn(Map.of(templateId, template));

        Map<String, List<String>> skills = lookup.skillsByTaskType(attemptId);

        assertThat(skills).containsExactly(Map.entry("SUMMARIZE_WRITTEN_TEXT", List.of("WRITING", "READING")));
    }

    @Test
    void theSkillFilterKeepsTheAnswersThatCountTowardsIt() {
        AiEvaluation summary = answer("SUMMARIZE_WRITTEN_TEXT");
        AiEvaluation essay = answer("WRITE_ESSAY");
        Map<String, List<String>> skills = Map.of("SUMMARIZE_WRITTEN_TEXT", List.of("WRITING", "READING"),
                "WRITE_ESSAY", List.of("WRITING"));

        assertThat(AnswerSkillLookup.countingTowards(List.of(summary, essay), skills, "reading"))
                .containsExactly(summary);
        assertThat(AnswerSkillLookup.countingTowards(List.of(summary, essay), skills, ""))
                .containsExactly(summary, essay);
        assertThat(AnswerSkillLookup.countingTowards(List.of(summary, essay), skills, "SPEAKING")).isEmpty();
    }

    private static AiEvaluation answer(String taskType) {
        AiEvaluation answer = mock(AiEvaluation.class);
        when(answer.getTaskType()).thenReturn(taskType);
        return answer;
    }

    private static ExamDefinitionItemResponse item(String taskType, String speaking, String writing, String reading,
            String listening) {
        ExamDefinitionItemResponse item = mock(ExamDefinitionItemResponse.class);
        when(item.taskType()).thenReturn(taskType);
        when(item.speakingWeight()).thenReturn(weight(speaking));
        when(item.writingWeight()).thenReturn(weight(writing));
        when(item.readingWeight()).thenReturn(weight(reading));
        when(item.listeningWeight()).thenReturn(weight(listening));
        return item;
    }

    private static BigDecimal weight(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
