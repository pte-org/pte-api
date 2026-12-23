package com.pte.itembank.internal.generation.pipeline;

import com.pte.itembank.internal.generation.llm.AnsweredModels;
import com.pte.itembank.internal.generation.config.GenerationLimits;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.ItemStage;
import com.pte.itembank.internal.generation.exception.GenerationCallBudgetExceededException;
import com.pte.itembank.internal.generation.job.AvoidTopicsProvider;
import com.pte.itembank.internal.generation.job.TopicInterpreter;
import com.pte.itembank.internal.generation.live.GenerationLiveContext;
import com.pte.itembank.internal.generation.live.GenerationLiveFeed;
import com.pte.itembank.internal.generation.llm.LlmProviderException;
import com.pte.itembank.internal.generation.review.LlmItemReviewer;
import com.pte.itembank.internal.generation.review.ReviewVerdict;
import com.pte.itembank.internal.generation.exception.GenerationMediaException;
import com.pte.itembank.internal.generation.exception.GenerationRequestInvalidException;
import com.pte.itembank.internal.generation.media.MediaRenderer;
import com.pte.itembank.internal.generation.review.ChartImageReviewer;
import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.stop.GenerationStoppedException;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.pte.itembank.internal.generation.pipeline.checkpoint.GenerationHeldException;
import com.pte.itembank.internal.generation.pipeline.checkpoint.ItemCheckpoint;
import com.pte.itembank.internal.generation.pipeline.checkpoint.StepHolds;
import com.pte.itembank.internal.generation.pipeline.mediastep.MediaStep;
import com.pte.itembank.internal.generation.review.ReviewFailure;
import com.pte.itembank.internal.generation.review.ReviewFeedback;
import java.util.List;

import static com.pte.itembank.internal.generation.pipeline.PipelineRules.canRewrite;
import static com.pte.itembank.internal.generation.pipeline.PipelineRules.isFixable;
import static com.pte.itembank.internal.generation.pipeline.PipelineRules.isPassing;
import static com.pte.itembank.internal.generation.pipeline.PipelineRules.outcomeFor;
import static com.pte.itembank.internal.generation.pipeline.PipelineRules.reportReview;
import static com.pte.itembank.internal.generation.pipeline.PipelineRules.stageAfter;

/**
 * Runs ONE question: generate → validate → duplicate check → review → save, with provider calls outside transactions.
 * Every failure is recorded on the item as an {@link ItemOutcome}; only outcomes are logged, never prompt or provider
 * data. Each step is reported to the live view; a finished step is kept, so a paused or step-held job goes on from it.
 */
@Service
public class GenerationPipeline {

    private static final Logger LOG = LoggerFactory.getLogger(GenerationPipeline.class);

    private final List<ItemGenerator> generators;
    private final GeneratedQuestionWriter writer;
    private final GenerationItemStateService itemState;
    private final QuestionGenerationProperties properties;
    private final AvoidTopicsProvider avoidTopicsProvider;
    private final LlmItemReviewer itemReviewer;
    private final MediaRenderer mediaRenderer;
    private final GenerationLiveFeed liveFeed;
    private final ChartImageReviewer imageReviewer;
    private final GenerationLimits allowance;
    private final StepHolds holds;
    private final TopicInterpreter topicInterpreter;

    public GenerationPipeline(List<ItemGenerator> generators, GeneratedQuestionWriter writer,
                              GenerationItemStateService itemState, QuestionGenerationProperties properties,
                              AvoidTopicsProvider avoidTopicsProvider, LlmItemReviewer itemReviewer,
                              MediaRenderer mediaRenderer, GenerationLiveFeed liveFeed,
                              ChartImageReviewer imageReviewer, GenerationLimits allowance, StepHolds holds,
                              TopicInterpreter topicInterpreter) {
        this.topicInterpreter = topicInterpreter;
        this.holds = holds;
        this.imageReviewer = imageReviewer;
        this.allowance = allowance;
        this.generators = generators;
        this.writer = writer;
        this.itemState = itemState;
        this.properties = properties;
        this.avoidTopicsProvider = avoidTopicsProvider;
        this.itemReviewer = itemReviewer;
        this.mediaRenderer = mediaRenderer;
        this.liveFeed = liveFeed;
    }

    public ItemOutcome runItem(JobClaim claim, CurrentUser caller, int index, Runnable renewLease) {
        GenerationLiveContext.open(liveFeed, claim.jobPublicId(), index);
        try {
            return run(claim, caller, index, renewLease);
        } finally {
            AnsweredModels.clear();
            GenerationLiveContext.close();
            liveFeed.itemEnded(claim.jobPublicId(), index);
        }
    }

    private ItemOutcome run(JobClaim claim, CurrentUser caller, int index, Runnable renewLease) {
        ItemCheckpoint resume = holds.load(claim, index).orElse(null);
        if (!advance(claim, index, resume == null ? ItemStage.GENERATING : stageAfter(resume.stage()))) {
            return ItemOutcome.LEASE_LOST;
        }
        // Media of the current draft not yet handed on: removed if the item fails (kept by a checkpoint on a pause).
        RenderedMedia stored = resume == null ? null : resume.media();
        boolean mediaSaved = resume != null && resume.media() != null;
        boolean keepMedia = false;
        try {
            int maxCalls = allowance.maxCallsPerItem();
            GenerationCallBudget budget = new GenerationCallBudget(resume == null ? maxCalls : resume.callsLeft(),
                    renewLease);

            ItemGenerator generator = generators.stream()
                    .filter(candidate -> candidate.supports(claim.taskTypeKey())).findFirst().orElse(null);
            if (generator == null) {
                return fail(claim, index, QuestionGenerationConstants.GENERATION_NO_GENERATOR, null,
                        ItemOutcome.FAILED);
            }

            String avoidTopics = avoidTopicsProvider.getAvoidTopicsForTaskType(claim.taskTypeKey(), claim.topicHint());
            GenerationRequest request = resume != null ? resume.request() : readTopic(new GenerationRequest(
                    claim.jobPublicId(), index, claim.taskTypeKey(), claim.cefrLevel(), claim.pool(), claim.topicHint(),
                    avoidTopics, null, claim.imageKind().resolve(claim.topicHint(), allowance.pictureEnabled())));
            MediaStep mediaStep = new MediaStep(properties, imageReviewer, liveFeed, mediaRenderer);
            // Write, review and make media until every reviewer passes or the calls (which also cap the rounds) run
            // out: a broken answer, a passing provider failure or a refusal goes back to the writer as feedback. Out of
            // calls on a content refusal, the last draft is still saved with the reviewer's notes for a person.
            String feedback = resume == null ? null : resume.feedback();
            int callsPerRound = properties.getLimits().getMaxCallsPerRound();
            int maxRounds = Math.max(1, maxCalls / callsPerRound);
            GeneratedItem item;
            ReviewVerdict verdict;
            for (int round = resume == null ? 1 : resume.round(); ; round++) {
                ItemCheckpoint.Stage done = resume == null ? null : resume.stage();
                if (resume != null) {
                    item = resume.item();
                    verdict = resume.verdict();
                    resume = null; // its draft is shown again, so the live view has it after a reload
                    liveFeed.draft(claim.jobPublicId(), index, round, item.question());
                } else {
                    if (round > 1) {
                        itemState.throwIfStopRequested(claim); // a cancel or a pause asked since the last round
                        holds.newRound(claim);
                        LOG.info("Generation round {} starts: jobId={}, item={}", round, claim.jobPublicId(), index);
                        advance(claim, index, ItemStage.GENERATING);
                    }
                    try {
                        item = generator.generate(feedback == null ? request : request.withFeedback(feedback), budget);
                    } catch (GenerationRequestInvalidException invalid) {
                        if (!isFixable(invalid.getCode()) || !canRewrite(budget, round, maxRounds, callsPerRound)) {
                            throw invalid;
                        }
                        feedback = QuestionGenerationConstants.FEEDBACK_INVALID + " " + invalid.getUserMessage();
                        continue;
                    } catch (LlmProviderException passing) {
                        if (!isPassing(passing.getType()) || !canRewrite(budget, round, maxRounds, callsPerRound)) {
                            throw passing;
                        }
                        continue; // the provider failed for a moment: ask again with the same feedback
                    }
                    liveFeed.draft(claim.jobPublicId(), index, round, item.question());
                    // A form-started question is not saved, so a duplicate on the last round is still shown to a person.
                    boolean duplicate = writer.isDuplicate(claim, item);
                    DuplicateCheck.report(claim.taskTypeKey(), item, duplicate);
                    if (duplicate && (claim.saveQuestions() || canRewrite(budget, round, maxRounds, callsPerRound))) {
                        if (!canRewrite(budget, round, maxRounds, callsPerRound)) {
                            return fail(claim, index, QuestionGenerationConstants.GENERATION_DUPLICATE_CONTENT,
                                    "The same content already exists for this task type.", ItemOutcome.FAILED);
                        }
                        feedback = QuestionGenerationConstants.FEEDBACK_DUPLICATE;
                        continue;
                    }
                    verdict = null;
                    if (item.draft() == null) {
                        break; // the stub generator: nothing to review or render
                    }
                    holds.reached(claim, index, new ItemCheckpoint(ItemCheckpoint.Stage.WRITTEN, round, feedback, request,
                            item, null, null, budget.remaining()));
                }
                if (done == null || !done.reached(ItemCheckpoint.Stage.REVIEWED)) {
                    advance(claim, index, ItemStage.REVIEWING);
                    verdict = itemReviewer.review(item, claim.taskTypeKey(), claim.cefrLevel(), budget, feedback);
                    reportReview(liveFeed, claim, index, verdict);
                    if (!verdict.isPassed()) {
                        if (canRewrite(budget, round, maxRounds, callsPerRound)) {
                            feedback = ReviewFeedback.of(verdict); // every failed check, not only the fix
                            continue;
                        }
                        // A question for the bank that no round got through the review is not saved: its media
                        // would be made for nothing. The criteria the last review failed are why it failed.
                        if (claim.saveQuestions()) {
                            return fail(claim, index, QuestionGenerationConstants.GENERATION_REVIEW_REFUSED,
                                    ReviewFailure.note(verdict, itemReviewer.criterionNames()), ItemOutcome.FAILED);
                        }
                        LOG.info("Generation item kept for a person after the last refusal: jobId={}, item={}",
                                claim.jobPublicId(), index);
                    }
                    holds.reached(claim, index, new ItemCheckpoint(ItemCheckpoint.Stage.REVIEWED, round, feedback, request,
                            item, verdict, null, budget.remaining()));
                }
                if (done == ItemCheckpoint.Stage.MEDIA) {
                    break; // made and checked in the earlier run: on to saving
                }
                // Media only after the text went through review, so nothing is spoken or drawn for a draft rewritten anyway.
                advance(claim, index, ItemStage.RENDERING_MEDIA);
                MediaStep.Result made = mediaStep.run(claim, index, caller, item, request, feedback,
                        canRewrite(budget, round, maxRounds, callsPerRound),
                        () -> advance(claim, index, ItemStage.REVIEWING));
                request = made.request();
                feedback = made.feedback();
                if (made.rewrite()) {
                    continue;
                }
                item = made.item();
                stored = made.stored();
                mediaSaved = true;
                holds.reached(claim, index, new ItemCheckpoint(ItemCheckpoint.Stage.MEDIA, round, feedback, request,
                        item, verdict, stored, budget.remaining()));
                break;
            }

            // From here the media belongs to the form or to the writer below, which removes it if saving fails.
            stored = null;
            // Asked from the question form: the person decides whether to save it, so the media stays for the form.
            if (!claim.saveQuestions()) {
                itemState.ready(claim, index);
                liveFeed.stage(claim.jobPublicId(), index, ItemStage.READY);
                return ItemOutcome.SAVED;
            }

            // The media is already stored: if the question cannot be created, remove it again.
            ItemOutcome outcome;
            try {
                outcome = writer.save(claim, caller, index, item, verdict);
            } catch (RuntimeException failure) {
                mediaRenderer.discard(item.question().audioPromptRef(), item.question().imagePromptRef(), caller);
                throw failure;
            }
            if (outcome != ItemOutcome.SAVED) {
                mediaRenderer.discard(item.question().audioPromptRef(), item.question().imagePromptRef(), caller);
            }
            return outcome;
        } catch (GenerationHeldException held) {
            keepMedia = mediaSaved;
            throw held; // the job waits at this step for Continue: the runner hands it back
        } catch (GenerationStoppedException stopped) {
            keepMedia = mediaSaved;
            return ItemOutcome.STOPPED; // not the question's fault: the runner settles the item
        } catch (LlmProviderException failure) {
            return fail(claim, index, failure.getType().code(), null, outcomeFor(failure.getType()));
        } catch (GenerationCallBudgetExceededException failure) {
            return fail(claim, index, QuestionGenerationConstants.GENERATION_CALL_BUDGET_EXCEEDED, null,
                    ItemOutcome.FAILED);
        } catch (GenerationMediaException media) {
            return fail(claim, index, media.getCode(), media.getUserMessage(), ItemOutcome.FAILED);
        } catch (GenerationRequestInvalidException invalid) {
            return fail(claim, index, invalid.getCode(), invalid.getUserMessage(), ItemOutcome.FAILED);
        } catch (DomainException rejected) {
            return fail(claim, index, QuestionGenerationConstants.GENERATION_ITEMBANK_REJECTED,
                    rejected.getMessage(), ItemOutcome.FAILED);
        } catch (RuntimeException unexpected) {
            LOG.warn("Generation item failed: jobId={}, item={}, errorType={}", claim.jobPublicId(), index,
                    unexpected.getClass().getSimpleName());
            return fail(claim, index, QuestionGenerationConstants.GENERATION_INTERNAL_ERROR, null,
                    ItemOutcome.FAILED);
        } finally {
            if (!keepMedia) {
                mediaRenderer.discard(stored, caller);
            }
        }
    }

    /** @return false when the lease was lost; the live view only hears of a stage the item really reached */
    private boolean advance(JobClaim claim, int index, ItemStage stage) {
        boolean moved = itemState.advance(claim, index, stage);
        if (moved) {
            liveFeed.stage(claim.jobPublicId(), index, stage);
        }
        return moved;
    }

    /** The topic hint read once, before the first round, so every round writes about the same subject. */
    private GenerationRequest readTopic(GenerationRequest request) {
        if (request.topicHint() == null || request.topicHint().isBlank()) {
            return request;
        }
        TopicInterpreter.Reading read = topicInterpreter.interpret(request.topicHint(), request.avoidTopics());
        return read == null ? request : request.withTopic(read.reading(), read.topic());
    }

    private ItemOutcome fail(JobClaim claim, int index, String code, String note, ItemOutcome outcome) {
        itemState.fail(claim, index, code, note);
        return outcome;
    }
}
