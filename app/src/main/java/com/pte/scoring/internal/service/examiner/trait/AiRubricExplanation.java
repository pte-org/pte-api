package com.pte.scoring.internal.service.examiner.trait;

import com.pte.scoring.dto.response.ExaminerRubricResponse;

import java.util.Map;

/** The rubric version an AI score was given under, and the band the AI chose for each of its traits. */
public record AiRubricExplanation(ExaminerRubricResponse rubric, Map<String, Integer> traitScores) {
}
