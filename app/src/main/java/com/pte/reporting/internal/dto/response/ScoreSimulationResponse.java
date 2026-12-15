package com.pte.reporting.internal.dto.response;

import com.pte.shared.formula.ScoreRounding;

import java.util.List;
import java.util.UUID;

/**
 * Simulated scores: each skill the template weights, and Overall when it weights all four (else null). Every chain
 * field comes from the same aggregation that scores real attempts, with the formula named here: the ACTIVE one unless the request asked for another version.
 */
public record ScoreSimulationResponse(UUID templatePublicId, String templateName, int templateVersion,
                                      List<SkillExplanationResponse> skills, SkillExplanationResponse overall,
                                      int formulaVersionNo, String formulaExpression,
                                      ScoreRounding formulaRounding) {
}
