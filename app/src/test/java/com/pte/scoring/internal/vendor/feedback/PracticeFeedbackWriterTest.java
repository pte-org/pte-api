package com.pte.scoring.internal.vendor.feedback;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.domain.enums.AiProviderCategory;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.FeedbackLanguage;
import com.pte.scoring.internal.vendor.gemini.GeminiRequest;
import com.pte.scoring.internal.vendor.gemini.GeminiResponse;
import com.pte.scoring.internal.vendor.gemini.StructuredModelClient;
import com.pte.scoring.support.SpeakingRubrics;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every AI-scored practice speaking answer leaves with feedback, and writing it never touches a score. */
class PracticeFeedbackWriterTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PASSAGE = "Yellow is considered as the most optimistic color.";
    private static final Map<String, Integer> TRAITS = Map.of("CONTENT", 7, "PRONUNCIATION", 3, "ORAL_FLUENCY", 4);

    private final StructuredModelClient model = mock(StructuredModelClient.class);
    private final PracticeFeedbackWriter writer = new PracticeFeedbackWriter(model, JSON);

    @Test
    void aSpokenAnswerGetsFeedbackFromTheTranscriptAndKeepsEveryScore() {
        givenModelAnswers("""
                {"feedback":"Phát âm khá rõ, còn ngập ngừng ở giữa câu.","tips":["Đọc theo cụm từ."],
                 "traitRationales":{"PRONUNCIATION":{"reason":"Rõ ràng.","evidence":"yellow"}}}""");

        AiScoreResult done = writer.complete(request(ScoringConstants.TASK_TYPE_READ_ALOUD), scored(
                "Yellow is considered the most optimistic color", ""));

        assertThat(done.feedback()).isEqualTo("Phát âm khá rõ, còn ngập ngừng ở giữa câu.");
        assertThat(done.rawScore()).isEqualTo(61);
        assertThat(done.subScores()).isEqualTo(TRAITS);
        JsonNode detail = JSON.readTree(done.detailJson());
        assertThat(detail.path("tips").get(0).asText()).isEqualTo("Đọc theo cụm từ.");
        assertThat(detail.path("traitRationales").path("PRONUNCIATION").path("reason").asText()).isEqualTo("Rõ ràng.");
        assertThat(detail.path("omittedWords").get(0).asText()).as("the scorer's detail is kept").isEqualTo("as");
        GeminiRequest sent = sent();
        assertThat(sent.audio()).as("the model reads text only").isNull();
        assertThat(sent.promptKey()).isEqualTo("PRACTICE_FEEDBACK_READ_ALOUD");
        assertThat(sent.userText()).contains(PASSAGE, "Yellow is considered the most optimistic color",
                "PRONUNCIATION (Pronunciation): 3 / 5", "ITEM SCORE: 61 / 100", "omittedWords");
        assertThat(sent.responseSchema().toString()).doesNotContain("INTEGER");
    }

    @Test
    void aRecordingWithoutSpeechGetsTheNoSpeechNoteWithoutAModelCall() {
        AiScoreResult silent = scored("", "");

        assertThat(writer.complete(request(ScoringConstants.TASK_TYPE_REPEAT_SENTENCE), silent).feedback())
                .isEqualTo(ScoringConstants.PRACTICE_NO_SPEECH_FEEDBACK_VI);
        assertThat(FeedbackLanguage.with("en", () -> writer.complete(
                request(ScoringConstants.TASK_TYPE_REPEAT_SENTENCE), silent).feedback()))
                .isEqualTo(ScoringConstants.PRACTICE_NO_SPEECH_FEEDBACK_EN);
        verify(model, never()).generate(any());
    }

    @Test
    void feedbackWithoutWordsIsAskedAgainThenFailsRetryably() {
        givenModelAnswers("""
                {"feedback":"...","tips":["..."],"traitRationales":{}}""");

        assertThatThrownBy(() -> writer.complete(request(ScoringConstants.TASK_TYPE_READ_ALOUD),
                scored("yellow is", "")))
                .isInstanceOfSatisfying(AiProviderException.class,
                        ex -> assertThat(ex.getReason()).isEqualTo(AiFailureReason.PROVIDER_RESPONSE_INVALID));
        verify(model, times(PracticeFeedbackWriter.MAX_ATTEMPTS)).generate(any());
    }

    @Test
    void anAnswerThatAlreadyHasFeedbackOrAModelScorerIsLeftAlone() {
        AiScoreResult withFeedback = scored("yellow", "Đã có nhận xét.");
        assertThat(writer.complete(request(ScoringConstants.TASK_TYPE_READ_ALOUD), withFeedback))
                .isSameAs(withFeedback);
        AiScoreResult describeImage = scored("a chart", "");
        assertThat(writer.complete(request(ScoringConstants.TASK_TYPE_DESCRIBE_IMAGE), describeImage))
                .isSameAs(describeImage);
        verify(model, never()).generate(any());
    }

    private void givenModelAnswers(String json) {
        when(model.generate(any())).thenReturn(new GeminiResponse(JSON.readTree(json), "text-model"));
    }

    private GeminiRequest sent() {
        ArgumentCaptor<GeminiRequest> captor = ArgumentCaptor.forClass(GeminiRequest.class);
        verify(model).generate(captor.capture());
        return captor.getValue();
    }

    private static AiScoringRequest request(String taskType) {
        boolean scripted = ScoringConstants.TASK_TYPE_READ_ALOUD.equals(taskType);
        return new AiScoringRequest(taskType, "media", scripted ? PASSAGE : null, scripted ? null : PASSAGE, null,
                null, null, null, UUID.randomUUID(), SpeakingRubrics.of(taskType), UUID.randomUUID());
    }

    private static AiScoreResult scored(String transcript, String feedback) {
        return new AiScoreResult(61, TRAITS, feedback, AiProviderCategory.REAL, "AZURE", "azure", null, transcript,
                "{\"wordCount\":8,\"omittedWords\":[\"as\"]}", false, UUID.randomUUID());
    }
}
