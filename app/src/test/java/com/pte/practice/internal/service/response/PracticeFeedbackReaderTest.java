package com.pte.practice.internal.service.response;

import com.pte.practice.internal.dto.response.PracticeAnswerFeedback;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The student sees the reasons, evidence, tips, word marks and measured inputs of a stored score detail. */
class PracticeFeedbackReaderTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void readsTheReasonsTipsAndWordMarks() {
        PracticeAnswerFeedback feedback = PracticeFeedbackReader.read(JSON, """
                {"scoreLabel":"UNVALIDATED","speech":{"accuracy":91.0},
                 "traitRationales":{"PRONUNCIATION":{"reason":"Rõ ràng.","evidence":"solar"},
                                    "ORAL_FLUENCY":{"reason":" ","evidence":""}},
                 "tips":["Đọc theo cụm từ.",""],
                 "wordMarks":[{"word":"of","mark":"OMITTED"},{"word":"very","mark":"INSERTED"},{"word":""}]}""");

        assertThat(feedback.traitReasons()).containsExactly(java.util.Map.entry("PRONUNCIATION", "Rõ ràng."));
        assertThat(feedback.tips()).containsExactly("Đọc theo cụm từ.");
        assertThat(feedback.wordMarks()).containsExactly(new PracticeAnswerFeedback.WordMark("of", "OMITTED"),
                new PracticeAnswerFeedback.WordMark("very", "INSERTED"));
        assertThat(feedback.traitEvidence()).containsExactly(java.util.Map.entry("PRONUNCIATION", "solar"));
        assertThat(feedback.speechMeasures()).containsOnlyKeys("PRONUNCIATION")
                .containsEntry("PRONUNCIATION", new PracticeAnswerFeedback.SpeechMeasure(91.0, null, null, null));
    }

    @Test
    void placesEachAzureScoreBetweenTheCutOffsTheVersionUsed() {
        PracticeAnswerFeedback feedback = PracticeFeedbackReader.read(JSON, """
                {"speech":{"accuracy":72.0,"oralFluencyInput":95.0,
                  "azureBandMapping":{"version":1,
                    "pronunciation":[{"band":1,"min":20.0},{"band":2,"min":50.0},{"band":3,"min":80.0}],
                    "oralFluency":[{"band":1,"min":20.0},{"band":2,"min":50.0},{"band":3,"min":80.0}]}},
                 "readAloudContent":{"wordCount":7,"achieved":5,"replacements":1,"omissions":1,"insertions":0}}""");

        assertThat(feedback.speechMeasures())
                .containsEntry("PRONUNCIATION", new PracticeAnswerFeedback.SpeechMeasure(72.0, 2, 50.0, 80.0))
                .containsEntry("ORAL_FLUENCY", new PracticeAnswerFeedback.SpeechMeasure(95.0, 3, 80.0, null));
        assertThat(feedback.contentCount()).isEqualTo(new PracticeAnswerFeedback.ContentCount(7, 5, 1, 1, 0));
    }

    @Test
    void aScoreBelowEveryCutOffIsBandZero() {
        PracticeAnswerFeedback feedback = PracticeFeedbackReader.read(JSON, """
                {"speech":{"accuracy":5.0,"azureBandMapping":{"pronunciation":[{"band":1,"min":20.0}]}}}""");

        assertThat(feedback.speechMeasures().get("PRONUNCIATION"))
                .isEqualTo(new PracticeAnswerFeedback.SpeechMeasure(5.0, 0, null, 20.0));
    }

    @Test
    void anOlderOrUnreadableDetailHasNoFeedback() {
        assertThat(PracticeFeedbackReader.read(JSON, null)).isNull();
        assertThat(PracticeFeedbackReader.read(JSON, "{\"scoreLabel\":\"UNVALIDATED\"}")).isNull();
        assertThat(PracticeFeedbackReader.read(JSON, "not json")).isNull();
        assertThat(PracticeFeedbackReader.read(JSON, "[1,2]")).isNull();
    }
}
