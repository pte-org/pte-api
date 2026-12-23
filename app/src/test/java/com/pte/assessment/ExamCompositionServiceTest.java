package com.pte.assessment;

import com.pte.assessment.domain.ExamVersion;
import com.pte.assessment.dto.response.ExamCompositionResponse;
import com.pte.assessment.domain.ExamCefrTarget;
import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.internal.repository.ExamDefinitionRepository;
import com.pte.assessment.internal.repository.ExamVersionRepository;
import com.pte.assessment.internal.service.assembly.AssemblyReport;
import com.pte.assessment.internal.service.assembly.CefrReport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExamCompositionServiceTest {

    private static final UUID TEMPLATE_ID = UUID.randomUUID();

    private final ExamVersionRepository repository = mock(ExamVersionRepository.class);
    private final ExamDefinitionRepository templates = mock(ExamDefinitionRepository.class);
    private final ExamCompositionService service = new ExamCompositionService(repository, templates);

    @Test
    void readsBackTheReportWrittenAtGeneration() {
        AssemblyReport report = AssemblyReport.independent("V2", 7L, Map.of("READ_ALOUD", 2), null)
                .withCefr(new CefrReport(Map.of("B1", 50, "B2", 50), Map.of("SPEAKING", Map.of("B1", 1, "B2", 1)),
                        Map.of("SPEAKING", Map.of("B1", 2)),
                        List.of(new CefrReport.Fallback("READ_ALOUD", "B2", "B1")), 0))
                .withRepeated(3);

        ExamCompositionResponse found = find(JsonMapper.builder().build().writeValueAsString(report)).orElseThrow();

        assertThat(found.cefrTarget()).containsEntry("B1", 50);
        assertThat(found.cefrQuotaBySkill().get("SPEAKING")).containsEntry("B2", 1);
        assertThat(found.cefrFallbacks())
                .containsExactly(new ExamCompositionResponse.CefrFallback("READ_ALOUD", "B2", "B1"));
        assertThat(found.totalSeconds()).isNull();
        assertThat(found.repeatedQuestions()).isEqualTo(3);
    }

    @Test
    void anExamWithoutAReadableReportStillNamesItsOwnTemplate() {
        template(null);

        for (String report : new String[] {null, "not json"}) {
            ExamCompositionResponse found = find(report).orElseThrow();
            assertThat(found.template()).isEqualTo(new ExamCompositionResponse.Template("PTE 22 task type", 3, false));
            assertThat(found.cefrTarget()).isEmpty();
            assertThat(found.cefrQuotaBySkill()).isEmpty();
            assertThat(found.customCefrMix()).isFalse();
        }
    }

    @Test
    void aMixThatDiffersFromTheTemplatesIsTheCentresOwn() {
        String report = JsonMapper.builder().build().writeValueAsString(AssemblyReport.independent("V2", 7L, Map.of(), null)
                .withCefr(new CefrReport(Map.of("B2", 100), Map.of(), Map.of(), List.of(), 0)));

        template("B1");
        ExamCompositionResponse custom = find(report).orElseThrow();
        assertThat(custom.cefrTarget()).containsOnlyKeys("B2");
        assertThat(custom.customCefrMix()).isTrue();

        template("B2");
        assertThat(find(report).orElseThrow().customCefrMix()).isFalse();
    }

    private void template(String onlyLevel) {
        ExamDefinition template = new ExamDefinition();
        template.setName("PTE 22 task type");
        template.setVersion(3);
        if (onlyLevel != null) {
            template.setCefrTargets(new java.util.ArrayList<>(List.of(new ExamCefrTarget(onlyLevel, 100))));
        }
        when(templates.findWithItemsByPublicId(TEMPLATE_ID)).thenReturn(Optional.of(template));
    }

    private Optional<ExamCompositionResponse> find(String report) {
        UUID id = UUID.randomUUID();
        ExamVersion version = new ExamVersion();
        version.setExamDefinitionPublicId(TEMPLATE_ID);
        version.setAssemblyReport(report);
        when(repository.findByPublicId(id)).thenReturn(Optional.of(version));
        return service.find(id);
    }
}
