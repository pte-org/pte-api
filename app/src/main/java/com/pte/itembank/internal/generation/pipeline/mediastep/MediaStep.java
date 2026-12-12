package com.pte.itembank.internal.generation.pipeline.mediastep;

import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.exception.GenerationMediaException;
import com.pte.itembank.internal.generation.live.GenerationLiveFeed;
import com.pte.itembank.internal.generation.media.MediaRenderer;
import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.pipeline.GeneratedItem;
import com.pte.itembank.internal.generation.pipeline.GenerationRequest;
import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.itembank.internal.generation.review.ChartImageReviewer;
import com.pte.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * The media step of one question: its audio or image is made from the reviewed draft and the image is checked. A
 * picture that cannot be made or is refused may fall back to a chart, audio of the wrong length or a refused image goes
 * back to the writer: then the round is written again. One instance per question run, since it counts the picture
 * refusals of that run.
 */
public final class MediaStep {

    private static final Logger LOG = LoggerFactory.getLogger(MediaStep.class);

    /**
     * What the step ended with: the media made (or none) and the item carrying it, or a rewrite with the request and
     * feedback of the next round.
     */
    public record Result(boolean rewrite, GenerationRequest request, String feedback, GeneratedItem item,
                         RenderedMedia stored) {

        static Result done(GeneratedItem item, RenderedMedia stored, GenerationRequest request, String feedback) {
            return new Result(false, request, feedback, item, stored);
        }

        static Result rewrite(GenerationRequest request, String feedback) {
            return new Result(true, request, feedback, null, null);
        }
    }

    private final GeneratedImageCheck images;
    private final MediaRenderer renderer;
    private final GenerationLiveFeed liveFeed;

    public MediaStep(QuestionGenerationProperties properties, ChartImageReviewer imageReviewer,
                     GenerationLiveFeed liveFeed, MediaRenderer renderer) {
        this.images = new GeneratedImageCheck(properties, imageReviewer, liveFeed, renderer);
        this.renderer = renderer;
        this.liveFeed = liveFeed;
    }

    /**
     * @param canRewrite another round still fits in the question's allowance
     * @param reviewing  moves the question to the reviewing stage while its image is checked
     * @throws GenerationMediaException when the media cannot be made and no rewrite can fix it
     */
    public Result run(JobClaim claim, int index, CurrentUser caller, GeneratedItem item, GenerationRequest request,
                      String feedback, boolean canRewrite, Runnable reviewing) {
        Optional<RenderedMedia> media;
        try {
            media = renderer.render(item.draft(), claim.taskTypeKey(), index,
                    claim.jobPublicId().getLeastSignificantBits(), caller, claim.pool(), claim.batchPosition());
        } catch (GenerationMediaException mediaFailure) {
            if (request.isPicture() && QuestionGenerationConstants.GENERATION_IMAGE_FAILED
                    .equals(mediaFailure.getCode()) && images.fallsBackToChart() && canRewrite) {
                return Result.rewrite(images.fallBack(claim.jobPublicId(), index, request,
                        mediaFailure.getUserMessage()), null);
            }
            if (!QuestionGenerationConstants.GENERATION_AUDIO_DURATION_OUT_OF_RANGE.equals(mediaFailure.getCode())
                    || !canRewrite) {
                throw mediaFailure;
            }
            LOG.info("Generation audio out of range: jobId={}, item={}", claim.jobPublicId(), index);
            return Result.rewrite(request,
                    QuestionGenerationConstants.FEEDBACK_AUDIO_LENGTH + " " + mediaFailure.getUserMessage());
        }
        if (media.isEmpty()) {
            return Result.done(item, null, request, feedback);
        }
        RenderedMedia made = media.get();
        GeneratedItem withMedia = item.withMedia(images.marked(made));
        String imageIssues;
        try {
            liveFeed.media(claim.jobPublicId(), index, made.audioPromptRef(), made.imagePromptRef());
            imageIssues = images.issues(claim.jobPublicId(), index, reviewing, caller, withMedia, made, canRewrite);
        } catch (RuntimeException failure) {
            // Stored but not handed on yet: nobody else would remove it (a stop or a pause included).
            renderer.discard(made, caller);
            throw failure;
        }
        if (imageIssues == null || !canRewrite) {
            return Result.done(withMedia, made, request, feedback);
        }
        // The image check already removed the refused image.
        if (request.isPicture() && images.pictureRefused() && images.fallsBackToChart()) {
            return Result.rewrite(images.fallBack(claim.jobPublicId(), index, request, imageIssues), null);
        }
        return Result.rewrite(request, QuestionGenerationConstants.FEEDBACK_IMAGE + " " + imageIssues);
    }
}
