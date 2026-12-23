package com.pte.itembank.internal.generation.live;

import com.pte.itembank.internal.generation.llm.LlmRole;

import com.pte.itembank.internal.generation.constant.GenerationLiveConstants;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What one item of a job looks like right now: its stage, the text each agent is writing and its media. */
final class LiveItem {

    private static final Set<String> REVIEW_CHECKS = Set.of(GenerationLiveConstants.CHECK_REVIEW_PROMPT,
            GenerationLiveConstants.CHECK_REVIEW_WRITE, GenerationLiveConstants.CHECK_REVIEW_VERDICT);

    private final int index;
    private final Map<LlmRole, StringBuilder> texts = new EnumMap<>(LlmRole.class);
    private final Map<LlmRole, Integer> attempts = new EnumMap<>(LlmRole.class);
    /** The end of what each agent thought in its current call, and how much it thought in all. */
    private final Map<LlmRole, StringBuilder> thoughts = new EnumMap<>(LlmRole.class);
    private final Map<LlmRole, Integer> thoughtChars = new EnumMap<>(LlmRole.class);
    private final Map<LlmRole, String> models = new EnumMap<>(LlmRole.class);
    /** The round each agent's current call began in. */
    private final Map<LlmRole, Integer> rounds = new EnumMap<>(LlmRole.class);
    private String stage;
    private LlmRole activeAgent;
    private UUID audioRef;
    private UUID imageRef;
    private LiveEvent.Draft draft;
    private LiveEvent.Review review;
    /** The checks of the current round, by step, in the order they started. */
    private final Map<String, LiveEvent.Check> checks = new LinkedHashMap<>();
    /** Rounds begun in this run: each starts with its prompt check, which a JSON retry does not send again. */
    private int round;
    /** The round {@link #review} was reported in. */
    private int reviewRound;
    /** The last content verdict and its round, kept apart from a picture's verdict that may follow it. */
    private LiveEvent.Review contentReview;
    private int contentReviewRound;
    /** The content review of an earlier round, kept once the reviewer begins in a later one. */
    private LiveEvent.PastReview pastReview;

    LiveItem(int index) {
        this.index = index;
    }

    /** @return the number of the call that starts */
    int begin(LlmRole agent, String model) {
        if (agent == LlmRole.REVIEWER) {
            keepEarlierReview(List.of());
        }
        activeAgent = agent;
        models.put(agent, model == null ? "" : model);
        rounds.put(agent, round);
        texts.put(agent, new StringBuilder());
        thoughts.put(agent, new StringBuilder());
        thoughtChars.put(agent, 0);
        return attempts.merge(agent, 1, Integer::sum);
    }

    void append(LlmRole agent, String delta) {
        texts.computeIfAbsent(agent, ignored -> new StringBuilder()).append(delta);
    }

    void think(LlmRole agent, String delta) {
        StringBuilder thought = thoughts.computeIfAbsent(agent, ignored -> new StringBuilder()).append(delta);
        thoughtChars.merge(agent, delta.length(), Integer::sum);
        // Only the end is ever shown; trimmed in batches so a long train of thought stays cheap to keep.
        if (thought.length() > 2 * GenerationLiveConstants.THINKING_TAIL_CHARS) {
            thought.delete(0, thought.length() - GenerationLiveConstants.THINKING_TAIL_CHARS);
        }
    }

    void stage(String newStage) {
        stage = newStage;
    }

    void media(UUID audio, UUID image) {
        audioRef = audio;
        imageRef = image;
    }

    void draft(LiveEvent.Draft latest) {
        draft = latest;
    }

    void review(LiveEvent.Review latest) {
        review = latest;
        reviewRound = round;
        if (GenerationLiveConstants.REVIEW_CONTENT.equals(latest.kind())) {
            contentReview = latest;
            contentReviewRound = round;
        }
    }

    /**
     * The reviewer's text of an earlier round becomes the past review, with that round's review checks (which name
     * its criteria), as soon as a later round begins; kept until the reviewer of a later round is done.
     */
    private void keepEarlierReview(List<LiveEvent.Check> reviewChecks) {
        StringBuilder text = texts.get(LlmRole.REVIEWER);
        int written = rounds.getOrDefault(LlmRole.REVIEWER, 0);
        if (text == null || text.isEmpty() || written >= round
                || (pastReview != null && pastReview.round() == written)) {
            return;
        }
        pastReview = new LiveEvent.PastReview(written, text.toString(), models.getOrDefault(LlmRole.REVIEWER, ""),
                contentReviewRound == written ? contentReview : null, reviewChecks);
    }

    void check(LiveEvent.Check latest) {
        if (GenerationLiveConstants.CHECK_PROMPT.equals(latest.step())) {
            // A new round: the media of the last one was refused and removed, so it is no longer shown. Its review
            // is kept with the checks that name its criteria, which the new round's checks replace.
            List<LiveEvent.Check> reviewChecks = checks.values().stream()
                    .filter(check -> REVIEW_CHECKS.contains(check.step())).toList();
            round++;
            keepEarlierReview(reviewChecks);
            checks.clear();
            audioRef = null;
            imageRef = null;
        }
        checks.put(latest.step(), latest);
    }

    LiveEvent.ItemSnapshot snapshot() {
        return new LiveEvent.ItemSnapshot(index, stage, activeAgent == null ? null : activeAgent.name(),
                text(LlmRole.GENERATOR), text(LlmRole.REVIEWER), audioRef, imageRef, draft, review,
                new ArrayList<>(checks.values()), round, review == null ? 0 : reviewRound, pastReview);
    }

    private LiveEvent.AgentText text(LlmRole agent) {
        StringBuilder text = texts.get(agent);
        if (text == null) {
            return null;
        }
        StringBuilder thought = thoughts.get(agent);
        String tail = thought == null ? "" : thought.substring(
                Math.max(0, thought.length() - GenerationLiveConstants.THINKING_TAIL_CHARS));
        return new LiveEvent.AgentText(attempts.getOrDefault(agent, 0), text.toString(), tail,
                thoughtChars.getOrDefault(agent, 0), models.getOrDefault(agent, ""), rounds.getOrDefault(agent, 0));
    }
}
