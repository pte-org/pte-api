package com.pte.attempt.internal.mapper;

import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.attempt.internal.service.cache.ExamItemView;
import com.pte.itembank.TaskRuntimeProfileDescriptor;
import com.pte.itembank.TaskRuntimeProfileRegistry;
import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DemoAnswerPayloadBuilderTest {

    private static final String SINGLE = """
            [{"text":"a","correct":false,"orderIndex":0},{"text":"b","correct":true,"orderIndex":1}]""";
    private static final String MULTIPLE = """
            [{"text":"a","correct":true,"orderIndex":2},{"text":"b","correct":false,"orderIndex":1},\
            {"text":"c","correct":true,"orderIndex":0}]""";
    private static final String PARAGRAPHS = """
            [{"text":"c","correct":false,"orderIndex":2},{"text":"a","correct":false,"orderIndex":0},\
            {"text":"b","correct":false,"orderIndex":1}]""";
    private static final String DRAG_AND_DROP = """
            [{"text":"a","correct":true,"orderIndex":0,"correctGapIndex":1},\
            {"text":"b","correct":false,"orderIndex":1},\
            {"text":"c","correct":true,"orderIndex":2,"correctGapIndex":0}]""";
    private static final String DROPDOWN = """
            [{"text":"a","correct":false,"orderIndex":0,"blankIndex":0},\
            {"text":"b","correct":true,"orderIndex":1,"blankIndex":0},\
            {"text":"c","correct":true,"orderIndex":2,"blankIndex":1}]""";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final DemoAnswerPayloadBuilder builder = new DemoAnswerPayloadBuilder(jsonMapper);
    private final ObjectiveScoringService scorer = new ObjectiveScoringService(jsonMapper);

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "MC_READING_SINGLE|1",
            "MC_LISTENING_SINGLE|1",
            "HIGHLIGHT_CORRECT_SUMMARY|1",
            "SELECT_MISSING_WORD|1",
    })
    void singleChoicePayloadScoresFull(String taskType, String expected) {
        assertScoresFull(item(taskType, SINGLE, null, null), expected);
    }

    @ParameterizedTest
    @CsvSource({"MC_READING_MULTIPLE", "MC_LISTENING_MULTIPLE"})
    void multipleChoicePayloadScoresFull(String taskType) {
        assertScoresFull(item(taskType, MULTIPLE, null, null), "0,2");
    }

    @Test
    void paragraphOrderPayloadScoresFull() {
        assertScoresFull(item("RE_ORDER_PARAGRAPHS", PARAGRAPHS, null, null), "0,1,2");
    }

    @Test
    void optionGapPayloadsScoreFull() {
        assertScoresFull(item("FILL_IN_THE_BLANKS_DRAG_AND_DROP", DRAG_AND_DROP, null, null), "2,0");
        assertScoresFull(item("FILL_IN_THE_BLANKS_DROPDOWN", DROPDOWN, null, null), "1,2");
    }

    @Test
    void referenceBasedPayloadsScoreFull() {
        assertScoresFull(item("FILL_IN_THE_BLANKS_TYPE_IN", "[]", "[\"London\",\"water\"]", null), "London,water");
        assertScoresFull(item("HIGHLIGHT_INCORRECT_WORDS", "[]", "[23,45]", null), "23,45");
        assertScoresFull(item("WRITE_FROM_DICTATION", "[]", "The library closes at nine.", null),
                "The library closes at nine.");
    }

    @Test
    void writtenTasksUseTheReferenceAnswer() {
        assertThat(builder.build(item("SUMMARIZE_WRITTEN_TEXT", "[]", null, " A summary. "))).isEqualTo("A summary.");
        assertThat(builder.build(item("SUMMARIZE_SPOKEN_TEXT", "[]", null, "A summary."))).isEqualTo("A summary.");
        assertThat(builder.build(item("WRITE_ESSAY", "[]", null, null))).isNull();
    }

    @Test
    void speakingAndUnusableKeysHaveNoSampleAnswer() {
        assertThat(builder.build(item("READ_ALOUD", "[]", "text", "text"))).isNull();
        assertThat(builder.build(item("MC_READING_SINGLE", "[]", null, null))).isNull();
        assertThat(builder.build(item("FILL_IN_THE_BLANKS_TYPE_IN", "[]", "not json", null))).isNull();
        assertThat(builder.build(item("HIGHLIGHT_INCORRECT_WORDS", "[]", null, null))).isNull();
    }

    @Test
    void runtimeRendererKeyDecidesTheEncoding() {
        TaskRuntimeProfileDescriptor runtime = TaskRuntimeProfileRegistry.descriptorFor("MC_READING_MULTIPLE");

        assertThat(builder.build(item("CUSTOM_TYPE", MULTIPLE, null, null, runtime))).isEqualTo("0,2");
    }

    private void assertScoresFull(ExamItemView item, String expectedPayload) {
        String payload = builder.build(item);

        assertThat(payload).isEqualTo(expectedPayload);
        assertThat(scorer.score(answer(item, payload), com.pte.scoring.rubric.ObjectiveRulePolicy.DEFAULT)).isEqualTo(100);
    }

    private static SubmittedAnswerView answer(ExamItemView item, String payload) {
        UUID id = UUID.randomUUID();
        return new SubmittedAnswerView(id, id, item.publicId(), id, id, id, item.taskType(), payload,
                item.correctAnswerText(), item.optionsJson(), false, null, item.referenceAnswerText(), null, null,
                null, "READING", item.runtime(), null, null, null, null);
    }

    private static ExamItemView item(String taskType, String optionsJson, String correct, String reference) {
        return item(taskType, optionsJson, correct, reference, null);
    }

    private static ExamItemView item(String taskType, String optionsJson, String correct, String reference,
            TaskRuntimeProfileDescriptor runtime) {
        return new ExamItemView(UUID.randomUUID(), 0, "READING", taskType, "title", "prompt", null, null, reference,
                correct, null, null, optionsJson, 0, 60, null, null, null, null, null, taskType, runtime, null, null,
                null, null);
    }
}
