package com.pte.itembank.internal.generation.live;

import com.pte.itembank.dto.request.CreateQuestionRequest;

import com.pte.itembank.internal.generation.domain.ItemStage;
import com.pte.itembank.internal.generation.llm.LlmRole;
import com.pte.itembank.internal.generation.llm.TokenSink;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where the worker reports what it is doing to the live view: the text the agents write, the stage of an item, its
 * media and the end of an item or a job. Reporting never fails the pipeline: a watcher that went away is dropped.
 */
@Component
public class GenerationLiveFeed {

    private final LiveJobRegistry registry;

    public GenerationLiveFeed(LiveJobRegistry registry) {
        this.registry = registry;
    }

    /** Where an agent's text for one item goes while the model writes it. */
    public TokenSink sink(UUID jobPublicId, int index, LlmRole agent) {
        LiveJob job = registry.open(jobPublicId);
        return new TokenSink() {
            @Override
            public void begin(String model) {
                job.begin(index, agent, model, registry.clock().instant());
            }

            @Override
            public void accept(String delta) {
                job.token(index, agent, delta, registry.clock().instant());
            }

            @Override
            public void thinking(String delta) {
                job.thinking(index, agent, delta, registry.clock().instant());
            }
        };
    }

    public void stage(UUID jobPublicId, int index, ItemStage stage) {
        registry.open(jobPublicId).stage(index, stage.name(), registry.clock().instant());
    }

    public void media(UUID jobPublicId, int index, UUID audioRef, UUID imageRef) {
        registry.open(jobPublicId).media(index, audioRef, imageRef, registry.clock().instant());
    }

    /** The generator's draft of an item, already in the question form's fields. */
    public void draft(UUID jobPublicId, int index, int attempt, CreateQuestionRequest fields) {
        registry.open(jobPublicId).draft(new LiveEvent.Draft(index, attempt, fields), registry.clock().instant());
    }

    /** A reviewer's verdict on an item: {@code kind} is CONTENT or IMAGE, {@code notes} the problems by check. */
    public void review(UUID jobPublicId, int index, String kind, boolean passed, String fixSuggestion,
                       Map<String, String> notes) {
        registry.open(jobPublicId).review(new LiveEvent.Review(index, kind, passed, fixSuggestion, notes),
                registry.clock().instant());
    }

    /** One check inside writing a draft; {@code step} and {@code status} are GenerationLiveConstants CHECK_ names. */
    public void check(UUID jobPublicId, int index, String step, String status, Map<String, String> facts,
                      List<LiveEvent.CheckDetail> details) {
        registry.open(jobPublicId).check(new LiveEvent.Check(index, step, status, Map.copyOf(facts),
                List.copyOf(details)), registry.clock().instant());
    }

    public void itemEnded(UUID jobPublicId, int index) {
        registry.open(jobPublicId).itemEnded(index, registry.clock().instant());
    }

    /** A worker took the job; a paused job run again starts a fresh live state (see {@link LiveJobRegistry#start}). */
    public void jobStarted(UUID jobPublicId) {
        registry.start(jobPublicId);
    }

    /** Step by step: the job waits for Continue; its stream and state go on at Continue (see {@link LiveJob#hold}). */
    public void jobHeld(UUID jobPublicId) {
        registry.open(jobPublicId).hold();
    }

    /** The run ended; a job held at a step (see {@link #jobHeld}) is not over, so its stream stays open. */
    public void jobEnded(UUID jobPublicId) {
        LiveJob job = registry.open(jobPublicId);
        if (!job.isHeld()) {
            job.finish(registry.clock().instant());
        }
    }
}
