package com.pte.scoring.internal.rubric.speech;

import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.speech.TokenAlignment;
import com.pte.scoring.internal.vendor.speech.TokenAlignment.Block;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Repeat Sentence Content 0-3 (Score Guide p.16), counted in code from the words of the sentence repeated in the
 * correct sequence (the aligned runs of the heard words against the sentence, hesitations ignored):
 * 3 = every word in sequence; 2 = at least 50% of the words; 1 = fewer than 50% but at least one; 0 = no word
 * (the Guide's "almost nothing"). Whole-number arithmetic, nothing is rounded.
 *
 * <p>A rubric version may set its own thresholds: the minimum share (%) of the sentence's words in sequence for each
 * level above 0. Level 0 is always "no word"; the default {@link #DEFAULT_THRESHOLDS} 0 / 50 / 100 give exactly the
 * Guide's levels above.
 */
public record RepeatSentenceContent(int sentenceWords, int wordsInSequence, int band) {

    public static final int NOTHING = 0;
    /** Minimum % of words in sequence for levels 1, 2 and 3: at least one word, half, all. */
    public static final List<Integer> DEFAULT_THRESHOLDS = List.of(0, 50, 100);
    private static final int PERCENT = 100;

    /** @throws AiProviderException when the sentence has no word: a broken item, never scored */
    public static RepeatSentenceContent measure(String sentence, String heard) {
        return measure(sentence, heard, List.of());
    }

    /**
     * Bands with the version's thresholds (levels 1..N); an empty list means {@link #DEFAULT_THRESHOLDS}.
     *
     * @throws AiProviderException when the sentence has no word: a broken item, never scored
     */
    public static RepeatSentenceContent measure(String sentence, String heard, List<Integer> thresholds) {
        List<String> reference = SpokenWords.reference(sentence);
        if (reference.isEmpty()) {
            throw new AiProviderException(ScoringConstants.SPEECH_REFERENCE_TEXT_EMPTY);
        }
        List<String> spoken = SpokenWords.heard(heard);
        int inSequence = 0;
        if (!spoken.isEmpty()) {
            List<Block> blocks = TokenAlignment.align(SpokenWords.join(reference), SpokenWords.join(spoken))
                    .blocks();
            inSequence = blocks.stream().mapToInt(Block::size).sum();
        }
        return new RepeatSentenceContent(reference.size(), inSequence,
                bandOf(inSequence, reference.size(), thresholds.isEmpty() ? DEFAULT_THRESHOLDS : thresholds));
    }

    public Map<String, Object> detail() {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("sentenceWords", sentenceWords);
        detail.put("wordsInSequence", wordsInSequence);
        detail.put("band", band);
        return detail;
    }

    /** The highest level whose share is reached ({@code inSequence × 100 ≥ threshold × total}); 0 for no word. */
    private static int bandOf(int inSequence, int total, List<Integer> thresholds) {
        if (inSequence == 0) {
            return NOTHING;
        }
        int band = NOTHING;
        for (int index = 0; index < thresholds.size(); index++) {
            if ((long) inSequence * PERCENT >= (long) thresholds.get(index) * total) {
                band = index + 1;
            }
        }
        return band;
    }
}
