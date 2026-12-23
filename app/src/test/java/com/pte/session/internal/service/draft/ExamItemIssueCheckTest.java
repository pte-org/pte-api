package com.pte.session.internal.service.draft;

import com.pte.assessment.dto.response.ResolvedExamItemResponse;
import com.pte.session.internal.dto.response.ExamAnswerKeyResponse;
import com.pte.session.internal.dto.response.ExamItemIssue;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExamItemIssueCheckTest {

    private final ExamItemAnswerReader reader = new ExamItemAnswerReader(JsonMapper.builder().build());
    private final ExamItemIssueCheck check = new ExamItemIssueCheck(reader);

    @Test
    void soundQuestionsHaveNoIssue() {
        assertThat(check.check(item("MC_READING_SINGLE", "Prompt", null,
                "[" + option("a", true, 0, null, null) + "," + option("b", false, 1, null, null) + "]"))).isEmpty();
        assertThat(check.check(item("RE_ORDER_PARAGRAPHS", null, null,
                "[" + option("a", false, 0, null, null) + "," + option("b", false, 1, null, null) + "]"))).isEmpty();
        assertThat(check.check(item("FILL_IN_THE_BLANKS_DRAG_AND_DROP", "x {{0}} y {{1}}", null,
                "[" + option("a", true, 0, null, 0) + "," + option("b", true, 1, null, 1) + ","
                        + option("c", false, 2, null, null) + "]"))).isEmpty();
        assertThat(check.check(item("FILL_IN_THE_BLANKS_TYPE_IN", "x {{0}} y {{1}}", "[\"a\",\"b\"]", null))).isEmpty();
        assertThat(check.check(item("HIGHLIGHT_INCORRECT_WORDS", "one two three", "[0,2]", null))).isEmpty();
    }

    @Test
    void singleAnswerQuestionWithTwoCorrectOptionsAndRepeatedText() {
        assertThat(check.check(item("MC_READING_SINGLE", "Prompt", null,
                "[" + option("Same", true, 0, null, null) + "," + option(" same ", true, 1, null, null) + "]")))
                .containsExactly(ExamItemIssue.MULTIPLE_ANSWERS, ExamItemIssue.DUPLICATE_OPTIONS);
    }

    @Test
    void writtenOrderThatDiffersFromTheScoredOrderIsAConflict() {
        String paragraphs = "[" + option("a", false, 0, null, null) + "," + option("b", false, 1, null, null) + "]";
        assertThat(check.check(item("RE_ORDER_PARAGRAPHS", null, "2, 1", paragraphs)))
                .containsExactly(ExamItemIssue.KEY_CONFLICT);
        assertThat(check.check(item("RE_ORDER_PARAGRAPHS", null, "1, 2", paragraphs))).isEmpty();
        assertThat(reader.read(item("RE_ORDER_PARAGRAPHS", null, "2, 1", paragraphs)).correctAnswers()).isEmpty();
    }

    @Test
    void gapWithoutAKeyIsAMismatch() {
        assertThat(check.check(item("FILL_IN_THE_BLANKS_DROPDOWN", "x {{0}} y {{1}}", null,
                "[" + option("a", true, 0, 0, null) + "," + option("b", false, 1, 1, null) + "]")))
                .containsExactly(ExamItemIssue.GAP_MISMATCH);
    }

    @Test
    void wordPositionOutsideThePromptAndUnreadableKeyAreInvalid() {
        assertThat(check.check(item("HIGHLIGHT_INCORRECT_WORDS", "one two", "[2]", null)))
                .containsExactly(ExamItemIssue.INVALID_ANSWER);
        assertThat(check.check(item("FILL_IN_THE_BLANKS_TYPE_IN", "x {{0}}", "word", null)))
                .containsExactly(ExamItemIssue.INVALID_ANSWER);
    }

    @Test
    void missingKeyAudioAndReferenceAreReported() {
        ResolvedExamItemResponse silent = build("WRITE_FROM_DICTATION", null, " ", null, null);
        assertThat(check.check(silent)).containsExactly(ExamItemIssue.NO_ANSWER, ExamItemIssue.MISSING_AUDIO);
        assertThat(check.check(item("REPEAT_SENTENCE", null, null, null)))
                .containsExactly(ExamItemIssue.MISSING_REFERENCE);
    }

    @Test
    void readsEachKindOfKey() {
        assertThat(reader.read(item("ANSWER_SHORT_QUESTION", null, "sun / the sun", null)).correctAnswers())
                .containsExactly("sun", "the sun");
        assertThat(reader.read(item("HIGHLIGHT_INCORRECT_WORDS", "one two", "[1]", null)).wordPositions())
                .containsExactly(1);
        assertThat(reader.read(item("FILL_IN_THE_BLANKS_DRAG_AND_DROP", "x {{0}}", null,
                "[" + option("a", true, 0, null, 0) + "]")).options())
                .containsExactly(new ExamAnswerKeyResponse.Option(0, "a", true, 0));
    }

    private static String option(String text, boolean correct, int order, Integer blank, Integer gap) {
        return "{\"text\":\"" + text + "\",\"correct\":" + correct + ",\"orderIndex\":" + order
                + ",\"blankIndex\":" + blank + ",\"correctGapIndex\":" + gap + "}";
    }

    private static ResolvedExamItemResponse item(String type, String prompt, String key, String options) {
        return build(type, prompt, key, options, UUID.randomUUID());
    }

    private static ResolvedExamItemResponse build(String type, String prompt, String key, String options, UUID audio) {
        return new ResolvedExamItemResponse(UUID.randomUUID(), UUID.randomUUID(), 0, "READING", type, type, type, type,
                "Title", prompt, audio, null, null, key, null, null, options, 0, 0, null, null, null, null, null,
                null, null, null, null, null, null);
    }
}
