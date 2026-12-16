package com.pte.reporting.internal.service.explain;

import com.pte.reporting.internal.dto.response.SkillExplanationResponse;
import com.pte.reporting.internal.dto.response.SkillTermResponse;
import com.pte.reporting.internal.service.aggregation.SkillTrace;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Copies a traced skill chain into its response shape; it computes nothing itself. */
final class ScoreExplanationMapper {

    private ScoreExplanationMapper() {
    }

    /** A skill or Overall chain as the vendor score simulation shows it. */
    static SkillExplanationResponse fromSkillTrace(String name, SkillTrace trace) {
        List<SkillTermResponse> terms = trace.terms().stream().map(term -> new SkillTermResponse(term.taskType(),
                term.weight(), term.average(), term.contribution(), term.excluded())).toList();
        Map<String, BigDecimal> inputs = new LinkedHashMap<>();
        trace.inputs().forEach((skill, value) -> inputs.put(skill.name(), value));
        return new SkillExplanationResponse(name, trace.score(), trace.sufficientData(), trace.weightedSum(),
                trace.totalWeight(), trace.ratio(), trace.scaledScore(), terms, trace.sums(), inputs,
                trace.scaleMin(), trace.scaleMax());
    }
}
