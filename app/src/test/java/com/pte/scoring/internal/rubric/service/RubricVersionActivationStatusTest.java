package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.repository.ScoringRubricActivationAuditRepository;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.assertRubricVersionError;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.defaultsJson;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.version;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** FR-04: a rubric version is activated only from PENDING; a DRAFT must be submitted and approved by someone else. */
class RubricVersionActivationStatusTest {

    private final ScoringRubricVersionRepository versions = mock(ScoringRubricVersionRepository.class);
    private final ScoringRubricActivationAuditRepository audits = mock(ScoringRubricActivationAuditRepository.class);
    private final RubricVersionService service = new RubricVersionService(versions, audits,
            new RubricParametersValidator(CATALOG, CODEC), Clock.fixed(Instant.parse("2026-11-27T08:00:00Z"),
            ZoneOffset.UTC));

    @Test
    void aDraftCannotBeActivatedDirectly() {
        ScoringRubricVersion draft = version(RubricVersionStatus.DRAFT, defaultsJson());
        when(versions.findByPublicId(draft.getPublicId())).thenReturn(Optional.of(draft));

        assertRubricVersionError(() -> service.activate(draft.getPublicId(), UUID.randomUUID(), null),
                HttpStatus.CONFLICT, RubricConstants.RUBRIC_VERSION_STATUS_INVALID);

        assertThat(draft.getStatus()).isEqualTo(RubricVersionStatus.DRAFT);
        verify(versions, never()).retireActive(any());
        verifyNoInteractions(audits);
    }
}
