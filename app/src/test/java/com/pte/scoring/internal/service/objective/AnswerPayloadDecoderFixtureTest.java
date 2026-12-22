package com.pte.scoring.internal.service.objective;

import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.support.SubmittedAnswerFixtures;
import com.pte.scoring.internal.dto.response.AnswerOptionView;
import com.pte.scoring.internal.dto.response.AnswerPayloadKind;
import com.pte.scoring.internal.dto.response.DecodedAnswerPayload;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the two structured Listening decoders against the versioned
 * cross-repo fixture. The fixture is loaded from scoring's vendored test
 * resource; its schema/version is independently guarded by
 * {@link ListeningPayloadFixtureSchemaTest}. Contract changes start in
 * pte-doc, then update both vendored copies and their expected-version constants.
 */
class AnswerPayloadDecoderFixtureTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final AnswerPayloadDecoder decoder = new AnswerPayloadDecoder(jsonMapper);

    @Test
    void fillBlanksListening_decodesTypedValuesAndPreservesTrailingEmptyGap() throws IOException {
        Map<String, Object> fixture = fixtureFor("FILL_IN_THE_BLANKS_TYPE_IN");

        DecodedAnswerPayload decoded = decoder.decode(answerFrom(fixture));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.POSITIONAL_SELECTION);
        assertThat(decoded.gapValues()).containsExactly("rapid", null, "forest", null);
        assertThat(decoded.text()).isNull();
        assertThat(decoded.options()).isNull();
        assertThat(decoded.wordIndices()).isNull();
    }

    @Test
    void highlightIncorrectWords_decodesTranscriptIndicesNotOptionIndexes() throws IOException {
        Map<String, Object> fixture = fixtureFor("HIGHLIGHT_INCORRECT_WORDS");

        DecodedAnswerPayload decoded = decoder.decode(answerFrom(fixture));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.WORD_INDICES);
        assertThat(decoded.wordIndices()).containsExactly(3, 7, 11);
        assertThat(decoded.text()).isNull();
        assertThat(decoded.options()).isNull();
        assertThat(decoded.gapValues()).isNull();
    }

    @Test
    void malformedWordIndices_areUnrecognizedAndRetainRawPayload() {
        DecodedAnswerPayload decoded = decoder.decode(
                answer("HIGHLIGHT_INCORRECT_WORDS", null, "3,not-an-index,7"));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.UNRECOGNIZED);
        assertThat(decoded.text()).isEqualTo("3,not-an-index,7");
        assertThat(decoded.wordIndices()).isNull();
    }

    @Test
    void existingTextSelectionAndAudioShapesRemainUnchanged() {
        DecodedAnswerPayload text = decoder.decode(
                answer("SUMMARIZE_SPOKEN_TEXT", null, "summary draft"));
        assertThat(text.kind()).isEqualTo(AnswerPayloadKind.TEXT);
        assertThat(text.text()).isEqualTo("summary draft");

        String optionsJson = "[{\"text\":\"A\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"B\",\"correct\":true,\"orderIndex\":1}]";
        DecodedAnswerPayload selection = decoder.decode(
                answer("MC_LISTENING_MULTIPLE", optionsJson, "1"));
        assertThat(selection.kind()).isEqualTo(AnswerPayloadKind.SELECTION);
        assertThat(selection.options()).hasSize(2);

        String mediaPublicId = "00000000-0000-0000-0000-000000000001";
        DecodedAnswerPayload audio = decoder.decode(answer("READ_ALOUD", null, mediaPublicId));
        assertThat(audio.kind()).isEqualTo(AnswerPayloadKind.AUDIO);
        assertThat(audio.mediaPublicId()).hasToString(mediaPublicId);
    }

    @Test
    void emptyOptionsArray_isTreatedAsNoOptionsAndDecodesAsText() {
        DecodedAnswerPayload essay = decoder.decode(answer("WRITE_ESSAY", "[]", "essay body"));

        assertThat(essay.kind()).isEqualTo(AnswerPayloadKind.TEXT);
        assertThat(essay.text()).isEqualTo("essay body");
    }

    @Test
    void emptyOptionsArray_keepsPositionalAndWordIndexDecoding() {
        DecodedAnswerPayload typeIn = decoder.decode(
                answer("FILL_IN_THE_BLANKS_TYPE_IN", "[]", "alpha,,gamma"));
        assertThat(typeIn.kind()).isEqualTo(AnswerPayloadKind.POSITIONAL_SELECTION);

        DecodedAnswerPayload highlight = decoder.decode(
                answer("HIGHLIGHT_INCORRECT_WORDS", " [ ] ", "3,7"));
        assertThat(highlight.kind()).isEqualTo(AnswerPayloadKind.WORD_INDICES);
    }

    @Test
    void typeIn_carriesTheAnswerKeyPerGapForHostReview() {
        DecodedAnswerPayload decoded = decoder.decode(SubmittedAnswerFixtures.answer(
                "FILL_IN_THE_BLANKS_TYPE_IN", "[]", "rapid,,forest", "[\"rapid\",\"river\",\"forest\"]"));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.POSITIONAL_SELECTION);
        assertThat(decoded.gapValues()).containsExactly("rapid", null, "forest");
        assertThat(decoded.correctGapValues()).containsExactly("rapid", "river", "forest");
    }

    @Test
    void typeIn_withoutAReadableAnswerKeyStillDecodesTheStudentValues() {
        DecodedAnswerPayload decoded = decoder.decode(SubmittedAnswerFixtures.answer(
                "FILL_IN_THE_BLANKS_TYPE_IN", "[]", "a,b", "not json"));

        assertThat(decoded.gapValues()).containsExactly("a", "b");
        assertThat(decoded.correctGapValues()).isNull();
    }

    @Test
    void reorderParagraphs_keepsTheOrderTheStudentArranged() {
        String optionsJson = "[{\"text\":\"first\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"second\",\"correct\":false,\"orderIndex\":1},"
                + "{\"text\":\"third\",\"correct\":false,\"orderIndex\":2}]";

        DecodedAnswerPayload decoded = decoder.decode(answer("RE_ORDER_PARAGRAPHS", optionsJson, "2,0,1"));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.SELECTION);
        assertThat(decoded.submittedOrder()).containsExactly(2, 0, 1);
        assertThat(decoded.options()).hasSize(3);
    }

    @Test
    void otherSelectionTasksDoNotCarryASubmittedOrder() {
        String optionsJson = "[{\"text\":\"A\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"B\",\"correct\":true,\"orderIndex\":1}]";

        assertThat(decoder.decode(answer("MC_LISTENING_MULTIPLE", optionsJson, "1")).submittedOrder()).isNull();
    }

    @Test
    void unparsableOptions_stayUnrecognized() {
        DecodedAnswerPayload decoded = decoder.decode(answer("MC_LISTENING_MULTIPLE", "not json", "1"));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.UNRECOGNIZED);
    }

    @Test
    void aSkippedQuestion_isEmptyForEveryTaskTypeAndStillListsItsOptions() {
        for (String[] skipped : new String[][] {
                {"ANSWER_SHORT_QUESTION", null, null}, {"READ_ALOUD", null, "  "}, {"WRITE_ESSAY", null, ""},
                {"FILL_IN_THE_BLANKS_TYPE_IN", null, ""}, {"HIGHLIGHT_INCORRECT_WORDS", null, null}}) {
            DecodedAnswerPayload decoded = decoder.decode(answer(skipped[0], skipped[1], skipped[2]));
            assertThat(decoded.kind()).as(skipped[0]).isEqualTo(AnswerPayloadKind.EMPTY);
            assertThat(decoded.text()).as(skipped[0]).isNull();
            assertThat(decoded.options()).as(skipped[0]).isNull();
        }

        String optionsJson = "[{\"text\":\"A\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"B\",\"correct\":true,\"orderIndex\":1}]";
        DecodedAnswerPayload choice = decoder.decode(answer("MC_READING_SINGLE", optionsJson, ""));
        assertThat(choice.kind()).isEqualTo(AnswerPayloadKind.EMPTY);
        assertThat(choice.options()).extracting(AnswerOptionView::text).containsExactly("A", "B");
        assertThat(choice.options()).noneMatch(AnswerOptionView::selectedByStudent);
    }

    @Test
    void nullTaskType_fallsBackToTextWithoutSetLookupFailure() {
        DecodedAnswerPayload decoded = decoder.decode(answer(null, null, "untyped payload"));

        assertThat(decoded.kind()).isEqualTo(AnswerPayloadKind.TEXT);
        assertThat(decoded.text()).isEqualTo("untyped payload");
    }

    private Map<String, Object> fixtureFor(String taskType) throws IOException {
        Map<String, Object> root = jsonMapper.readValue(fixtureJson(), new TypeReference<>() {
        });
        List<?> fixtures = (List<?>) root.get("fixtures");
        for (Object rawFixture : fixtures) {
            Map<?, ?> fixture = (Map<?, ?>) rawFixture;
            if (taskType.equals(fixture.get("taskType"))) {
                @SuppressWarnings("unchecked")
                Map<String, Object> typedFixture = (Map<String, Object>) fixture;
                return typedFixture;
            }
        }
        throw new IllegalStateException("Fixture entry is missing for taskType=" + taskType);
    }

    private SubmittedAnswerView answerFrom(Map<String, Object> fixture) {
        return answer(
                (String) fixture.get("taskType"),
                (String) fixture.get("optionsJson"),
                (String) fixture.get("payload"));
    }

    private SubmittedAnswerView answer(String taskType, String optionsJson, String payload) {
        return SubmittedAnswerFixtures.answer(taskType, optionsJson, payload);
    }

    private String fixtureJson() {
        try (InputStream stream = getClass().getResourceAsStream(
                "/fixtures/listening-payload-contract.json")) {
            if (stream == null) {
                throw new IllegalStateException(
                        "Vendored Listening payload fixture is missing from scoring test resources: "
                                + "/fixtures/listening-payload-contract.json");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read vendored Listening payload fixture", ex);
        }
    }
}
