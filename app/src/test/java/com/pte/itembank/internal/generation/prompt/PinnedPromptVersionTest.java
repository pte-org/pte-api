package com.pte.itembank.internal.generation.prompt;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.PromptTexts;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.repository.AiPromptVersionRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** An exam session pinned to a prompt version is sent that version, also once a newer one has replaced it. */
class PinnedPromptVersionTest {

    private static final PromptContentCodec CODEC = new PromptContentCodec(JsonMapper.builder().build());
    private static final Instant NOW = Instant.parse("2026-12-15T08:00:00Z");
    private static final String KEY = "WRITE_ESSAY";

    private final AiPromptVersionRepository versions = mock(AiPromptVersionRepository.class);
    private final PromptTextsService texts = new PromptTextsService(versions, CODEC, Clock.systemUTC());

    @Test
    void aRetiredVersionStillResolvesForTheSessionPinnedToIt() {
        AiPromptVersion retired = stored(AiPromptKind.SCORER, KEY, "Old role text.");
        retired.retire(NOW);
        UUID id = UUID.randomUUID();
        when(versions.findByPublicId(id)).thenReturn(Optional.of(retired));

        Optional<PromptTexts.ActivePrompt> prompt = texts.version(PromptTexts.SCORING_CATEGORY, KEY, id, List.of());

        assertThat(prompt).isPresent();
        assertThat(prompt.get().text()).contains("Old role text.");
    }

    @Test
    void aVersionOfAnotherPromptIsNeverSent() {
        UUID id = UUID.randomUUID();
        when(versions.findByPublicId(id)).thenReturn(Optional.of(stored(AiPromptKind.SCORER, "READ_ALOUD", "x")));

        assertThat(texts.version(PromptTexts.SCORING_CATEGORY, KEY, id, List.of())).isEmpty();
    }

    @Test
    void aDraftIsNeverSent() {
        UUID id = UUID.randomUUID();
        AiPromptVersion draft = AiPromptVersion.draft(AiPromptKind.SCORER, KEY, 2, CODEC.write(content("Draft.")),
                "hash", UUID.randomUUID());
        when(versions.findByPublicId(id)).thenReturn(Optional.of(draft));

        assertThat(texts.version(PromptTexts.SCORING_CATEGORY, KEY, id, List.of())).isEmpty();
    }

    private static AiPromptVersion stored(AiPromptKind kind, String key, String role) {
        PromptContent content = content(role);
        return AiPromptVersion.seeded(kind, key, CODEC.write(content), CODEC.hash(content), NOW);
    }

    private static PromptContent content(String role) {
        return new PromptContent("Title", List.of(),
                List.of(new PromptContent.Section("role", "Role", List.of(Block.text("", role)))));
    }
}
