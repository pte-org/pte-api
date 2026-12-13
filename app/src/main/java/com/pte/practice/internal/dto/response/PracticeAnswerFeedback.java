package com.pte.practice.internal.dto.response;

import java.util.List;
import java.util.Map;

/**
 * The feedback that came with an AI score, beyond its summary text: why each trait got its level, what to do next,
 * for a read-out task the words the student left out or added, and what the level rests on so the student can check
 * it against the scoring criteria.
 *
 * @param traitReasons  trait key -> one-sentence reason (Vietnamese for answers the model heard itself)
 * @param tips          one or two concrete actions that would raise the score
 * @param wordMarks     for Read Aloud and Repeat Sentence: omitted reference words and inserted words
 * @param traitEvidence trait key -> the words of the answer the model quoted for that level
 * @param speechMeasures trait key -> the Azure score behind a machine-banded trait and the cut-offs it fell between
 * @param contentCount  for Read Aloud: the counted words behind Content; null otherwise
 */
public record PracticeAnswerFeedback(Map<String, String> traitReasons, List<String> tips, List<WordMark> wordMarks,
                                     Map<String, String> traitEvidence, Map<String, SpeechMeasure> speechMeasures,
                                     ContentCount contentCount) {

    public PracticeAnswerFeedback {
        traitReasons = traitReasons == null ? Map.of() : Map.copyOf(traitReasons);
        tips = tips == null ? List.of() : List.copyOf(tips);
        wordMarks = wordMarks == null ? List.of() : List.copyOf(wordMarks);
        traitEvidence = traitEvidence == null ? Map.of() : Map.copyOf(traitEvidence);
        speechMeasures = speechMeasures == null ? Map.of() : Map.copyOf(speechMeasures);
    }

    /** {@code mark} is OMITTED or INSERTED. */
    public record WordMark(String word, String mark) {
    }

    /**
     * An Azure score (0-100) and where it fell in the rubric version's cut-offs. {@code band}, {@code from} and
     * {@code below} are null for a result scored before the cut-offs were stored; {@code below} is null at the top
     * band.
     */
    public record SpeechMeasure(double value, Integer band, Double from, Double below) {
    }

    /** Read Aloud Content: passage words, words still credited, and each kind of error. */
    public record ContentCount(int wordCount, int achieved, int replacements, int omissions, int insertions) {
    }
}
