package com.pte.session.internal.dto.response;

import java.util.List;
import java.util.UUID;

/** The answer key of an exam, for the centre that owns it to check its questions. Never sent to a student. */
public record ExamAnswerKeyResponse(UUID snapshotPublicId, List<Item> items) {

    /**
     * The key of one question. {@code correctAnswers} holds typed keys (one per gap, the accepted short answers, or
     * the dictated sentence), {@code wordPositions} the zero-based positions of the wrong words in the prompt, and
     * {@code referenceAnswer} a model answer or transcript.
     */
    public record Item(UUID snapshotItemPublicId, List<Option> options, List<String> correctAnswers,
            List<Integer> wordPositions, String referenceAnswer) {
    }

    /** {@code gapIndex} is the zero-based gap an option belongs to; null when the question has no gaps. */
    public record Option(int orderIndex, String text, boolean correct, Integer gapIndex) {
    }
}
