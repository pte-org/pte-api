package com.pte.reporting.internal.service.explain;

import com.pte.reporting.internal.dto.response.SkillExplanationResponse;
import com.pte.reporting.internal.dto.response.SkillTermResponse;
import com.pte.reporting.internal.service.aggregation.SkillTrace;

import java.util.List;

/** Copies a traced skill chain into its response shape; it computes nothing itself. */
final class ScoreExplanationMapper {

    private ScoreExplanationMapper() {
    }

    /** A skill or Overall chain as the vendor score simulation shows it. */
    static SkillExplanationResponse fromSkillTrace(String name, SkillTrace trace) {
        List<SkillTermResponse> terms = trace.terms().stream().map(term -> new SkillTermResponse(term.taskType(),
                term.weight(), term.average(), term.contribution(), term.excluded())).toList();
        return new SkillExplanationResponse(name, trace.score(), trace.sufficientData(), trace.weightedSum(),
                trace.totalWeight(), trace.ratio(), trace.scaledScore(), terms);
    }
}
