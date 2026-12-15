package com.pte.scoring.internal.rubric.dto;

import com.pte.scoring.rubric.ScoreTrace;
import java.util.UUID;

/**
 * A simulated item score. {@code totalAchieved} and {@code totalMax} are the two sums the percentage is divided from,
 * so the step-by-step explanation shows the server's figures; both are null when a gate zeroed the item, because the
 * scorer stops before adding anything up.
 */
public record RubricSimulationResponse(UUID rubricVersionPublicId, int rawScore, Integer formBand,
                                      ScoreTrace scoreTrace, Integer totalAchieved, Integer totalMax) {
}
