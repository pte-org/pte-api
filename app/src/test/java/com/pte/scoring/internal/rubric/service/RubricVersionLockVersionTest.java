package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.internal.rubric.repository.ScoringRubricActivationAuditRepository;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * A submit or a reject answers with the lock version the row now has, so the editor that made the change can save
 * again without a false concurrent-change conflict.
 */
@DataJpaTest
class RubricVersionLockVersionTest {

    @Autowired
    private ScoringRubricVersionRepository versions;

    private RubricVersionService service() {
        return new RubricVersionService(versions, mock(ScoringRubricActivationAuditRepository.class),
                mock(RubricParametersValidator.class), Clock.fixed(Instant.parse("2026-12-22T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void submitAndRejectAnswerWithTheLockVersionTheRowNowHas() {
        ScoringRubricVersion draft = versions.saveAndFlush(
                ScoringRubricVersion.draft(1, "{}", 1, UUID.randomUUID()));
        long created = draft.getLockVersion();

        ScoringRubricVersion submitted = service().submit(draft.getPublicId());
        assertThat(submitted.getLockVersion()).isEqualTo(created + 1);

        ScoringRubricVersion rejected = service().reject(draft.getPublicId(), UUID.randomUUID(), "Revise weights.");
        assertThat(rejected.getLockVersion()).isEqualTo(created + 2);
    }
}
