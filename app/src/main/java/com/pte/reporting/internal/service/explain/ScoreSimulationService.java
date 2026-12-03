package com.pte.reporting.internal.service.explain;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.reporting.internal.dto.request.ScoreSimulationRequest;
import com.pte.reporting.internal.dto.response.ScoreSimulationResponse;
import com.pte.reporting.internal.dto.response.SkillExplanationResponse;
import com.pte.reporting.internal.exception.SimulationTemplateNotFoundException;
import com.pte.reporting.internal.service.aggregation.AggregationCore;
import com.pte.reporting.internal.service.aggregation.AggregationTrace;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The vendor simulator's skill and Overall step: typed task-type averages through {@link AggregationCore}, the
 * computation behind every published 10-90 score, with a platform template's weights. Reads no attempt or answer.
 */
@Service
public class ScoreSimulationService {

    private final ExamDefinitionService templates;

    public ScoreSimulationService(ExamDefinitionService templates) {
        this.templates = templates;
    }

    @Transactional(readOnly = true)
    public ScoreSimulationResponse simulate(ScoreSimulationRequest request) {
        ExamDefinitionResponse template = request.templatePublicId() == null
                ? templates.getActive()
                : templates.getByPublicId(request.templatePublicId());
        if (template.tenantId() != null) {
            throw new SimulationTemplateNotFoundException();
        }
        AggregationTrace trace = AggregationCore.simulate(template.items(), request.taskTypeAverages());
        List<SkillExplanationResponse> skills = trace.skills().entrySet().stream()
                .map(entry -> ScoreExplanationMapper.fromSkillTrace(entry.getKey().name(), entry.getValue()))
                .toList();
        SkillExplanationResponse overall = trace.overall() == null ? null
                : ScoreExplanationMapper.fromSkillTrace(ReportingConstants.OVERALL, trace.overall());
        return new ScoreSimulationResponse(template.publicId(), template.name(), template.version(), skills, overall);
    }
}
