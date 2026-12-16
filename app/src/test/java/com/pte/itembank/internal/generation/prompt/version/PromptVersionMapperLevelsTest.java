package com.pte.itembank.internal.generation.prompt.version;

import com.pte.identity.IdentityService;
import com.pte.itembank.PromptDocument;
import com.pte.itembank.ScoringPromptSource;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PromptVersionMapperLevelsTest {

    private final ScoringPromptSource scoringPrompts = mock(ScoringPromptSource.class);
    private final PromptVersionMapper mapper = new PromptVersionMapper(PromptVersionTestKit.CODEC,
            new PromptUserNames(mock(IdentityService.class)), scoringPrompts);

    private AiPromptVersion scorer(String levelsText) {
        PromptContent content = new PromptContent("WRITE_ESSAY", List.of(), List.of(
                new PromptContent.Section("role", "Role", List.of(PromptDocument.Block.text("", "You score."))),
                new PromptContent.Section("levels", "Scoring criteria",
                        List.of(PromptDocument.Block.text("", levelsText)))));
        return AiPromptVersion.seeded(AiPromptKind.SCORER, "WRITE_ESSAY", PromptVersionTestKit.CODEC.write(content),
                PromptVersionTestKit.CODEC.hash(content), Instant.EPOCH);
    }

    private static String levelsOf(PromptContent content) {
        return content.sections().stream().filter(section -> section.id().equals("levels")).findFirst()
                .orElseThrow().blocks().get(0).text();
    }

    @Test
    void aScoringPromptShowsTheLevelsOfTheActiveRubricVersion() {
        when(scoringPrompts.find("WRITE_ESSAY")).thenReturn(Optional.of(new PromptDocument("SCORING", "WRITE_ESSAY",
                "WRITE_ESSAY", List.of(new PromptDocument.Section("levels", "Scoring criteria", true,
                List.of(PromptDocument.Block.text("", "Edited on the rubric page.")))), "")));

        assertThat(levelsOf(mapper.toResponse(scorer("Stored long ago.")).content()))
                .isEqualTo("Edited on the rubric page.");
    }

    @Test
    void theStoredLevelsStayWhenTheCatalogHasNoSuchPrompt() {
        assertThat(levelsOf(mapper.toResponse(scorer("Stored long ago.")).content())).isEqualTo("Stored long ago.");
    }
}
