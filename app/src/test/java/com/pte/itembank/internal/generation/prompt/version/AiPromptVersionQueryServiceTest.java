package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.constant.PromptVersionConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptProposalStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class AiPromptVersionQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    private final PromptVersionTestKit kit = new PromptVersionTestKit();
    private final AiPromptVersionQueryService service = new AiPromptVersionQueryService(kit.repository, kit.mapper);

    @Test
    void listsTheOpenProposalOfEachPromptWithItsStepAndAuthor() {
        UUID author = UUID.randomUUID();
        AiPromptVersion pending = AiPromptVersion.draft(AiPromptKind.SCORER, "DESCRIBE_IMAGE", 3, "{}", "h3", author);
        pending.submit(NOW);
        AiPromptVersion liveScorer = AiPromptVersion.seeded(AiPromptKind.SCORER, "DESCRIBE_IMAGE", "{}", "h1", NOW);
        AiPromptVersion draft = AiPromptVersion.draft(AiPromptKind.GENERATOR, "READ_ALOUD", 2, "{}", "h2", author);
        AiPromptVersion liveGenerator = AiPromptVersion.seeded(AiPromptKind.GENERATOR, "READ_ALOUD", "{}", "h1", NOW);
        AiPromptVersion untouched = AiPromptVersion.seeded(AiPromptKind.GENERATOR, "REPEAT_SENTENCE", "{}", "h1", NOW);
        when(kit.repository.findByStatusInOrderByVersionNoDesc(any()))
                .thenReturn(List.of(pending, draft, liveScorer, liveGenerator, untouched));

        List<PromptProposalStatus> proposals = service.openProposals();

        assertThat(proposals).containsExactlyInAnyOrder(
                new PromptProposalStatus(PromptVersionConstants.CATEGORY_SCORING, "DESCRIBE_IMAGE", "PENDING", 3, author),
                new PromptProposalStatus(PromptVersionConstants.CATEGORY_GENERATION, "READ_ALOUD", "DRAFT", 2, author));
    }
}
