package com.pte.scoring.internal.vendor.llm;

import com.pte.itembank.PromptTexts;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.FeedbackLanguage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A scoring call is sent with the prompt in use on the AI prompt pages, and says which one went out. */
class StoredPromptModelClientTest {

    private final StructuredModelClient vendor = mock(StructuredModelClient.class);
    private final PromptTexts prompts = mock(PromptTexts.class);
    private final StoredPromptModelClient client = new StoredPromptModelClient(vendor, prompts);

    @Test
    void theStoredVersionInUseReplacesTheCatalogText() {
        UUID version = UUID.randomUUID();
        when(prompts.active(PromptTexts.SCORING_CATEGORY, "WRITE_ESSAY"))
                .thenReturn(Optional.of(new PromptTexts.ActivePrompt("Stored prompt v3", 3, version)));
        when(vendor.generate(any())).thenReturn(response());

        ModelResponse answer = client.generate(request("WRITE_ESSAY"));

        ArgumentCaptor<ModelRequest> sent = ArgumentCaptor.forClass(ModelRequest.class);
        verify(vendor).generate(sent.capture());
        assertThat(sent.getValue().systemInstruction()).isEqualTo("Stored prompt v3");
        assertThat(answer.prompt()).isEqualTo(new PromptUsed("WRITE_ESSAY", PromptUsed.SOURCE_STORED, 3, version,
                StoredPromptModelClient.sha256("Stored prompt v3")));
    }

    @Test
    void theAdministratorsInstructionsAreRepeatedAfterTheAnswer() {
        when(prompts.active(PromptTexts.SCORING_CATEGORY, "WRITE_ESSAY")).thenReturn(Optional.of(
                new PromptTexts.ActivePrompt("Stored prompt v4", 4, UUID.randomUUID(), "Binding: give every trait 2.")));
        when(vendor.generate(any())).thenReturn(response());

        client.generate(request("WRITE_ESSAY"));

        ArgumentCaptor<ModelRequest> sent = ArgumentCaptor.forClass(ModelRequest.class);
        verify(vendor).generate(sent.capture());
        assertThat(sent.getValue().userText()).endsWith("\n\nBinding: give every trait 2.");
    }

    @Test
    void anExamAnswerIsSentTheVersionItsSessionIsPinnedTo_notTheVersionInUse() {
        UUID pinned = UUID.randomUUID();
        when(prompts.version(PromptTexts.SCORING_CATEGORY, "WRITE_ESSAY", pinned, List.of()))
                .thenReturn(Optional.of(new PromptTexts.ActivePrompt("Pinned prompt v2", 2, pinned)));
        when(vendor.generate(any())).thenReturn(response());

        ModelResponse answer = client.generate(request("WRITE_ESSAY").withPinnedPrompt(pinned));

        ArgumentCaptor<ModelRequest> sent = ArgumentCaptor.forClass(ModelRequest.class);
        verify(vendor).generate(sent.capture());
        assertThat(sent.getValue().systemInstruction()).isEqualTo("Pinned prompt v2");
        assertThat(answer.prompt().versionNo()).isEqualTo(2);
        verify(prompts, never()).active(any(), any());
    }

    @Test
    void aPinnedVersionThatNoLongerResolvesFailsTheAnswer_insteadOfSendingAnotherPrompt() {
        UUID pinned = UUID.randomUUID();
        when(prompts.version(any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> client.generate(request("WRITE_ESSAY").withPinnedPrompt(pinned)))
                .isInstanceOf(AiProviderException.class)
                .hasMessage(ScoringConstants.AI_PROMPT_PIN_UNRESOLVED);
        verifyNoInteractions(vendor);
    }

    @Test
    void withNothingStoredTheCatalogTextGoesOutAndIsSaidSo() {
        when(prompts.active(any(), any())).thenReturn(Optional.empty());
        when(vendor.generate(any())).thenReturn(response());

        ModelResponse answer = client.generate(request("WRITE_ESSAY"));

        assertThat(answer.prompt().source()).isEqualTo(PromptUsed.SOURCE_CATALOG);
        assertThat(answer.prompt().sha256()).isEqualTo(StoredPromptModelClient.sha256("catalog text"));
    }

    @Test
    void aCallWithoutAPromptKeyIsPassedThrough() {
        when(vendor.generate(any())).thenReturn(response());

        assertThat(client.generate(request(null)).prompt()).isNull();
        verifyNoInteractions(prompts);
    }

    @Test
    void theStudentsFeedbackLanguageFollowsTheStoredPrompt_andWinsOverTheLanguageItNames() {
        when(prompts.active(PromptTexts.SCORING_CATEGORY, "WRITE_ESSAY")).thenReturn(Optional.of(
                new PromptTexts.ActivePrompt("Write the feedback in Vietnamese.", 3, UUID.randomUUID())));
        when(vendor.generate(any())).thenReturn(response());

        FeedbackLanguage.with("en", () -> client.generate(request("WRITE_ESSAY")));

        ArgumentCaptor<ModelRequest> sent = ArgumentCaptor.forClass(ModelRequest.class);
        verify(vendor).generate(sent.capture());
        assertThat(sent.getValue().systemInstruction())
                .startsWith("Write the feedback in Vietnamese.")
                .endsWith("whatever language is named above. Keep each evidence quote exactly as the candidate "
                        + "said or wrote it, and keep the transcript verbatim.")
                .contains("in English");
    }

    @Test
    void aCallWithoutAPromptKeyGetsTheLanguageToo_andNothingIsAddedOutsideAPracticeCall() {
        when(vendor.generate(any())).thenReturn(response());

        FeedbackLanguage.with("vi", () -> client.generate(request(null)));
        client.generate(request(null));

        ArgumentCaptor<ModelRequest> sent = ArgumentCaptor.forClass(ModelRequest.class);
        verify(vendor, org.mockito.Mockito.times(2)).generate(sent.capture());
        assertThat(sent.getAllValues().get(0).systemInstruction()).contains("in Vietnamese");
        assertThat(sent.getAllValues().get(1).systemInstruction()).isEqualTo("catalog text");
    }

    private static ModelRequest request(String key) {
        return new ModelRequest("catalog text", "answer", Map.of(), List.of(), null, key);
    }

    private static ModelResponse response() {
        return new ModelResponse(JsonMapper.builder().build().readTree("{}"), "m");
    }
}
