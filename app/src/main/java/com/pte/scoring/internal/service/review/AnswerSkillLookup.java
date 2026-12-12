package com.pte.scoring.internal.service.review;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionItemResponse;
import com.pte.attempt.AttemptService;
import com.pte.scoring.domain.AiEvaluation;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Which skill scores each task type of one attempt counts towards: the skills the attempt's pinned exam template
 * weights it for. One task type can count towards several.
 */
@Component
public class AnswerSkillLookup {

    private static final List<Map.Entry<String, Function<ExamDefinitionItemResponse, BigDecimal>>> SKILLS = List.of(
            Map.entry("SPEAKING", ExamDefinitionItemResponse::speakingWeight),
            Map.entry("WRITING", ExamDefinitionItemResponse::writingWeight),
            Map.entry("READING", ExamDefinitionItemResponse::readingWeight),
            Map.entry("LISTENING", ExamDefinitionItemResponse::listeningWeight));

    private final AttemptService attemptService;
    private final ExamDefinitionService examDefinitionService;

    public AnswerSkillLookup(AttemptService attemptService, ExamDefinitionService examDefinitionService) {
        this.attemptService = attemptService;
        this.examDefinitionService = examDefinitionService;
    }

    /** The answers that count towards the chosen skill; all of them when no skill is chosen. */
    static List<AiEvaluation> countingTowards(List<AiEvaluation> answers, Map<String, List<String>> skills,
            String skill) {
        if (skill == null || skill.isBlank()) {
            return answers;
        }
        String chosen = skill.toUpperCase(Locale.ROOT);
        return answers.stream()
                .filter(answer -> skills.getOrDefault(answer.getTaskType(), List.of()).contains(chosen))
                .toList();
    }

    /** Skills by task type; a task type that counts towards none is absent. The caller has checked tenant access. */
    public Map<String, List<String>> skillsByTaskType(UUID attemptPublicId) {
        UUID templateId = attemptService.getScoreContext(attemptPublicId).examDefinitionPublicId();
        if (templateId == null) {
            return Map.of();
        }
        Map<String, List<String>> skills = new HashMap<>();
        for (ExamDefinitionItemResponse item : examDefinitionService.getByPublicIds(Set.of(templateId))
                .get(templateId).items()) {
            List<String> counted = new ArrayList<>();
            SKILLS.forEach(skill -> {
                BigDecimal weight = skill.getValue().apply(item);
                if (weight != null && weight.signum() > 0) {
                    counted.add(skill.getKey());
                }
            });
            if (!counted.isEmpty()) {
                skills.put(item.taskType(), List.copyOf(counted));
            }
        }
        return skills;
    }
}
