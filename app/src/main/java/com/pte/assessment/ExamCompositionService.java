package com.pte.assessment;

import com.pte.assessment.domain.ExamCefrTarget;
import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.ExamVersion;
import com.pte.assessment.dto.response.ExamCompositionResponse;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.assessment.internal.repository.ExamVersionRepository;
import com.pte.assessment.internal.service.assembly.CefrReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Reads back how an exam's questions were chosen, from the report stored with the exam. */
@Service
public class ExamCompositionService {

    private static final Logger log = LoggerFactory.getLogger(ExamCompositionService.class);

    private final ExamVersionRepository examVersionRepository;
    private final ExamDefinitionRepository examDefinitionRepository;
    private final JsonMapper reportReader;

    public ExamCompositionService(ExamVersionRepository examVersionRepository,
            ExamDefinitionRepository examDefinitionRepository) {
        this.examVersionRepository = examVersionRepository;
        this.examDefinitionRepository = examDefinitionRepository;
        this.reportReader = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    }

    /** For an exam built before the report existed, only the template it came from is known. */
    @Transactional(readOnly = true)
    public Optional<ExamCompositionResponse> find(UUID examVersionPublicId) {
        return examVersionRepository.findByPublicId(examVersionPublicId).map(this::compose);
    }

    private ExamCompositionResponse compose(ExamVersion version) {
        StoredReport report = read(version);
        CefrReport cefr = report.cefr();
        Optional<ExamDefinition> template = version.getExamDefinitionPublicId() == null ? Optional.empty()
                : examDefinitionRepository.findWithItemsByPublicId(version.getExamDefinitionPublicId());
        Map<String, Integer> templateMix = template.map(ExamCompositionService::mixOf).orElse(Map.of());
        // The report says what the exam was really drawn to; the template only answers when no mix was recorded.
        boolean drawnToMix = cefr != null && cefr.target() != null && !cefr.target().isEmpty();
        List<ExamCompositionResponse.CefrFallback> fallbacks = cefr == null || cefr.fallbacks() == null ? List.of()
                : cefr.fallbacks().stream()
                        .map(item -> new ExamCompositionResponse.CefrFallback(item.taskTypeKey(), item.wanted(), item.used()))
                        .toList();
        return new ExamCompositionResponse(drawnToMix ? cefr.target() : templateMix,
                cefr == null || cefr.quotaBySkill() == null ? Map.of() : cefr.quotaBySkill(), fallbacks,
                report.totalSeconds() == null || report.totalSeconds() <= 0 ? null : report.totalSeconds(),
                report.repeatedQuestions(),
                template.map(source -> new ExamCompositionResponse.Template(source.getName(), source.getVersion(),
                        source.getTenantId() != null)).orElse(null),
                drawnToMix && template.isPresent() && !cefr.target().equals(templateMix));
    }

    private static Map<String, Integer> mixOf(ExamDefinition template) {
        return template.getCefrTargets().stream()
                .collect(Collectors.toUnmodifiableMap(ExamCefrTarget::level, ExamCefrTarget::percent));
    }

    private StoredReport read(ExamVersion version) {
        String json = version.getAssemblyReport();
        if (json == null || json.isBlank()) {
            return StoredReport.NONE;
        }
        try {
            return reportReader.readValue(json, StoredReport.class);
        } catch (JacksonException ex) {
            log.warn("Assembly report of exam version {} cannot be read", version.getPublicId(), ex);
            return StoredReport.NONE;
        }
    }

    /** The parts of the stored report shown to a centre. */
    private record StoredReport(Long totalSeconds, CefrReport cefr, Integer repeatedQuestions) {

        static final StoredReport NONE = new StoredReport(null, null, null);
    }
}
