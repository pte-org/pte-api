package com.pte.scoring.internal.service.ai;

import com.pte.itembank.PromptTexts;
import com.pte.scoring.internal.repository.ScoringPromptPinRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Pins an exam session to the scoring prompt version in use when its first answer of a task type is scored, the way
 * an exam is pinned to its rubric version. Scoring is spread over many host requests (late submissions, retries of
 * failed answers), so without the pin a prompt activated in between would score one session with two prompts.
 */
@Service
public class ExamPromptPinService implements ScoringPromptPins {

    private final ScoringPromptPinRepository pins;
    private final PromptTexts prompts;
    private final Clock clock;

    public ExamPromptPinService(ScoringPromptPinRepository pins, PromptTexts prompts, Clock clock) {
        this.pins = pins;
        this.prompts = prompts;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Optional<UUID> pin(UUID tenantId, UUID sessionPublicId, String promptKey) {
        Optional<UUID> pinned = pins.findPinnedVersion(tenantId, sessionPublicId, promptKey);
        if (pinned.isPresent()) {
            return pinned;
        }
        Optional<UUID> inUse = prompts.active(PromptTexts.SCORING_CATEGORY, promptKey)
                .map(PromptTexts.ActivePrompt::versionPublicId);
        if (inUse.isEmpty()) {
            return Optional.empty();
        }
        pins.insertIfAbsent(UUID.randomUUID(), clock.instant(), tenantId, sessionPublicId, promptKey, inUse.get());
        // Read back rather than return inUse: another worker may have pinned the session a moment earlier.
        return pins.findPinnedVersion(tenantId, sessionPublicId, promptKey);
    }
}
