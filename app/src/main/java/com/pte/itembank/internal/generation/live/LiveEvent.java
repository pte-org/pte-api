package com.pte.itembank.internal.generation.live;

import com.pte.itembank.dto.request.CreateQuestionRequest;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The payloads of the live stream of a job; each record is the JSON data of one event. */
public final class LiveEvent {

    /**
     * An agent's text of the current call and how many calls it made for the item so far. {@code thinking} is the end
     * of what a reasoning model thought in this call (at most GenerationLiveConstants.THINKING_TAIL_CHARS) and
     * {@code thinkingChars} how much it thought in all; empty and 0 for a model that does not stream its reasoning.
     * {@code model} is the model that answered this call. {@code round} is the writing round the call began in
     * (see {@link ItemSnapshot#round()}), so a review written in an earlier round is not taken for the current one.
     */
    public record AgentText(int attempt, String text, String thinking, int thinkingChars, String model, int round) {
    }

    /**
     * {@code activeAgent} is the agent that started last: the writer rewrites a rejected draft while reviewing.
     *
     * @param round the writing round this run is in (1 for its first), counted from the rounds begun; 0 before the
     *              first. Unlike {@code generator.attempt} it does not count a JSON retry or a fallback model's call.
     * @param reviewRound the round {@code review} was reported in; 0 when there is none
     * @param pastReview the content review of an earlier round, once the reviewer works on a later one; else null
     */
    public record ItemSnapshot(int index, String stage, String activeAgent, AgentText generator, AgentText reviewer,
                               UUID audioRef, UUID imageRef, Draft draft, Review review, List<Check> checks,
                               int round, int reviewRound, PastReview pastReview) {
    }

    /**
     * The content review an earlier round finished, kept once the reviewer begins in a later round: the reviewer's
     * text is then the new review's, and a page opened meanwhile still shows why the draft was written again.
     * {@code verdict} is null when the round's verdict was not reported; {@code checks} are that round's review
     * checks, whose details name each criterion it answered.
     */
    public record PastReview(int round, String text, String model, Review verdict, List<Check> checks) {
    }

    /**
     * One check of the current round of writing (see GenerationLiveConstants.EVENT_CHECK): facts by name for its
     * summary line, and details listed under it in order.
     */
    public record Check(int index, String step, String status, Map<String, String> facts, List<CheckDetail> details) {
    }

    /**
     * One line under a check. {@code unit} says how to read it: CHARS, WORDS or ITEMS give {@code count}; TEXT gives
     * {@code text}; PRESENT only names {@code key}, a field the model wrote.
     */
    public record CheckDetail(String key, String unit, String text, Integer count) {
    }

    /**
     * The generator's latest draft as the question form's fields (task type, prompt, answers, options, word limits),
     * so a page can show it in the form itself. {@code attempt} rises when a rejected draft is written again.
     */
    public record Draft(int index, int attempt, CreateQuestionRequest fields) {
    }

    /** What a reviewer said: {@code kind} is CONTENT (the text) or IMAGE (a drawn chart); notes are by check. */
    public record Review(int index, String kind, boolean passed, String fixSuggestion, Map<String, String> notes) {
    }

    public record Snapshot(List<ItemSnapshot> items, boolean finished) {
    }

    /** {@code model} is the model that answers this call (empty when the gateway does not say). */
    public record Begin(int index, String agent, int attempt, String model) {
    }

    public record Token(int index, String agent, String delta) {
    }

    public record Thinking(int index, String agent, String delta) {
    }

    public record Stage(int index, String stage) {
    }

    public record Media(int index, UUID audioRef, UUID imageRef) {
    }

    public record Item(int index) {
    }

    public record End(boolean finished) {
    }

    private LiveEvent() {
    }
}
