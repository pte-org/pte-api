package com.pte.reporting.internal.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * Simulated 10-90 scores: each skill the template weights, and Overall when it weights all four (else null). Every
 * chain field comes from the same aggregation that scores real attempts.
 */
public record ScoreSimulationResponse(UUID templatePublicId, String templateName, int templateVersion,
                                      List<SkillExplanationResponse> skills, SkillExplanationResponse overall) {
}
