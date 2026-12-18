package com.pte.scoring.internal.service.ai;

import com.pte.itembank.PromptTexts;
import com.pte.scoring.internal.repository.ScoringPromptPinRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** One exam session is scored with one prompt version per task type, whatever is activated meanwhile. */
class ExamPromptPinServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T08:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID SESSION = UUID.randomUUID();
    private static final String KEY = "SUMMARIZE_WRITTEN_TEXT";

    private final ScoringPromptPinRepository pins = mock(ScoringPromptPinRepository.class);
    private final PromptTexts prompts = mock(PromptTexts.class);
    private final ExamPromptPinService service = new ExamPromptPinService(pins, prompts,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aSessionAlreadyPinnedKeepsItsVersion_evenAfterANewerOneIsActivated() {
        UUID pinned = UUID.randomUUID();
        when(pins.findPinnedVersion(TENANT, SESSION, KEY)).thenReturn(Optional.of(pinned));

        assertThat(service.pin(TENANT, SESSION, KEY)).contains(pinned);
        verifyNoInteractions(prompts);
        verify(pins, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
    }

    @Test
    void theFirstAnswerScoredPinsTheVersionInUse() {
        UUID inUse = UUID.randomUUID();
        when(pins.findPinnedVersion(TENANT, SESSION, KEY)).thenReturn(Optional.empty(), Optional.of(inUse));
        when(prompts.active(PromptTexts.SCORING_CATEGORY, KEY))
                .thenReturn(Optional.of(new PromptTexts.ActivePrompt("prompt", 3, inUse)));

        assertThat(service.pin(TENANT, SESSION, KEY)).contains(inUse);
        verify(pins).insertIfAbsent(any(), any(), eq(TENANT),
                eq(SESSION), eq(KEY),
                eq(inUse));
    }

    @Test
    void aWorkerThatLosesThePinningRaceUsesTheVersionTheOtherOnePinned() {
        UUID inUse = UUID.randomUUID();
        UUID pinnedFirst = UUID.randomUUID();
        when(pins.findPinnedVersion(TENANT, SESSION, KEY)).thenReturn(Optional.empty(), Optional.of(pinnedFirst));
        when(prompts.active(PromptTexts.SCORING_CATEGORY, KEY))
                .thenReturn(Optional.of(new PromptTexts.ActivePrompt("prompt", 4, inUse)));

        assertThat(service.pin(TENANT, SESSION, KEY)).contains(pinnedFirst);
    }

    @Test
    void withNoStoredPromptNothingIsPinned() {
        when(pins.findPinnedVersion(TENANT, SESSION, KEY)).thenReturn(Optional.empty());
        when(prompts.active(PromptTexts.SCORING_CATEGORY, KEY)).thenReturn(Optional.empty());

        assertThat(service.pin(TENANT, SESSION, KEY)).isEmpty();
        verify(pins, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
    }
}
