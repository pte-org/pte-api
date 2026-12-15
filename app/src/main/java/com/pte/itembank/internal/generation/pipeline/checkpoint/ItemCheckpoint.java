package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.pipeline.GeneratedItem;
import com.pte.itembank.internal.generation.pipeline.GenerationRequest;
import com.pte.itembank.internal.generation.review.ReviewVerdict;

/**
 * What one question has finished, kept between runs of its job: a paused or step-held job goes on from the step after
 * {@code stage} instead of writing the question again. A step cut short by a pause is done again.
 *
 * @param round     the writing round the question is in
 * @param feedback  what the writer was last told to fix; null on the first round
 * @param request   the request of the round (a picture may have fallen back to a chart)
 * @param item      the written question; with its media attached from {@link Stage#MEDIA}
 * @param verdict   the reviewer's verdict; null before {@link Stage#REVIEWED}
 * @param media     the stored media; null before {@link Stage#MEDIA}
 * @param callsLeft provider calls the question may still make
 */
public record ItemCheckpoint(Stage stage, int round, String feedback, GenerationRequest request, GeneratedItem item,
                             ReviewVerdict verdict, RenderedMedia media, int callsLeft) {

    /** The image bytes are only needed by the image check, done before the media is kept: they are not stored. */
    public ItemCheckpoint {
        media = media == null || media.imagePng() == null ? media
                : new RenderedMedia(media.audioPromptRef(), media.imagePromptRef(), media.meta());
    }

    /** The last step finished, in the order a question goes through them. */
    public enum Stage {
        /** Written and checked (JSON, task rules, duplicates). */
        WRITTEN,
        /** Reviewed: passed, or kept for a person after the last refusal. */
        REVIEWED,
        /** Its audio or image made and the image checked. */
        MEDIA;

        public boolean reached(Stage step) {
            return compareTo(step) >= 0;
        }
    }
}
