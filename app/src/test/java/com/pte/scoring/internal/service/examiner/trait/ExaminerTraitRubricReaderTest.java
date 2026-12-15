package com.pte.scoring.internal.service.examiner.trait;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.session.SessionService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.defaultsJson;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.version;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The examiner screen reads the same rubric pin as the AI scorer: the exam's own, then its template's. */
class ExaminerTraitRubricReaderTest {

    private static final String WE = "WRITE_ESSAY";

    private final ScoringRubricVersionRepository versions = mock(ScoringRubricVersionRepository.class);
    private final ExamDefinitionService definitions = mock(ExamDefinitionService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final ExaminerTraitRubricReader reader = new ExaminerTraitRubricReader(versions,
            new RubricResolver(versions, CATALOG, CODEC, definitions, sessions));

    @Test
    void anExamPinnedWhenItsPaperWasGeneratedIsReadInsteadOfItsTemplatesPin() {
        ScoringRubricVersion examPin = stored(RubricVersionStatus.ACTIVE);
        ScoringRubricVersion templatePin = stored(RubricVersionStatus.RETIRED);
        UUID session = UUID.randomUUID();
        UUID template = UUID.randomUUID();
        when(sessions.rubricVersionOf(session)).thenReturn(Optional.of(examPin.getPublicId()));
        when(definitions.getByPublicId(template)).thenReturn(pinnedTo(templatePin.getPublicId()));

        var read = reader.readMany(List.of(answer(session, template), answer(session, template)));

        assertThat(read.values()).allSatisfy(rubric ->
                assertThat(rubric.versionPublicId()).isEqualTo(examPin.getPublicId()));
        verify(sessions, times(1)).rubricVersionOf(session);
    }

    @Test
    void anExamMadeBeforeTheExamPinFallsBackToItsTemplatesPin() {
        ScoringRubricVersion templatePin = stored(RubricVersionStatus.RETIRED);
        UUID session = UUID.randomUUID();
        UUID template = UUID.randomUUID();
        when(sessions.rubricVersionOf(session)).thenReturn(Optional.empty());
        when(definitions.getByPublicId(template)).thenReturn(pinnedTo(templatePin.getPublicId()));

        assertThat(reader.read(answer(session, template)).versionPublicId()).isEqualTo(templatePin.getPublicId());
    }

    private ScoringRubricVersion stored(RubricVersionStatus status) {
        ScoringRubricVersion row = version(status, defaultsJson());
        when(versions.findByPublicId(row.getPublicId())).thenReturn(Optional.of(row));
        return row;
    }

    private static AiEvaluation answer(UUID session, UUID template) {
        return new AiEvaluation(UUID.randomUUID(), session, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                template, WE, "WRITING", ScoringMethod.AI_TEXT);
    }

    private static ExamDefinitionResponse pinnedTo(UUID rubricVersionPublicId) {
        return new ExamDefinitionResponse(UUID.randomUUID(), "STD", 1, "Standard", "ACTIVE", null, List.of(), null,
                null, null, null, null, null, null, null, null, List.of(), List.of(), rubricVersionPublicId);
    }
}
