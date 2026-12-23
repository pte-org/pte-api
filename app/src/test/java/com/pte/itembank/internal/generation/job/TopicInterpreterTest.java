package com.pte.itembank.internal.generation.job;

import com.pte.itembank.internal.generation.draft.TopicHintReading;
import com.pte.itembank.internal.generation.llm.LlmFailureType;
import com.pte.itembank.internal.generation.llm.LlmGateway;
import com.pte.itembank.internal.generation.llm.LlmProviderException;
import com.pte.itembank.internal.generation.llm.LlmRole;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TopicInterpreterTest {

    private final LlmGateway gateway = mock(LlmGateway.class);
    private final TopicInterpreter interpreter = new TopicInterpreter(gateway, new JsonMapper());

    private void answers(String json) {
        when(gateway.completeJsonUnstreamed(eq(LlmRole.GENERATOR), any(), any())).thenReturn(json);
    }

    @Test
    void aWordThatOnlySuggestsASubjectIsTakenAsThatSubject() {
        answers("{\"reading\": \"RELATED\", \"topic\": \"Laughter and comedy\"}");

        assertThat(interpreter.interpret("hihi", "Pottery"))
                .isEqualTo(new TopicInterpreter.Reading(TopicHintReading.RELATED, "Laughter and comedy"));
        verify(gateway).completeJsonUnstreamed(eq(LlmRole.GENERATOR), any(), contains("<topic>hihi</topic>"));
        verify(gateway, never()).completeJson(any(), any(), any());
    }

    @Test
    void textWithNoMeaningGetsATopicTheAiChose() {
        answers("{\"reading\": \"NONE\", \"topic\": \"A Community Garden\"}");

        assertThat(interpreter.interpret("aagawgawgwagwg", null).reading()).isEqualTo(TopicHintReading.NONE);
    }

    @Test
    void theHintIsKeptAsTypedWhenTheCallOrItsAnswerFails() {
        answers("not json");
        assertThat(interpreter.interpret("Technology", null))
                .isEqualTo(new TopicInterpreter.Reading(TopicHintReading.AS_GIVEN, "Technology"));

        when(gateway.completeJsonUnstreamed(any(), any(), any()))
                .thenThrow(new LlmProviderException(LlmFailureType.UNAVAILABLE));
        assertThat(interpreter.interpret("Technology", null).topic()).isEqualTo("Technology");
    }

    @Test
    void anAnswerWithoutATopicKeepsTheHint() {
        answers("{\"reading\": \"RELATED\", \"topic\": \"\"}");

        assertThat(interpreter.interpret("haha", null))
                .isEqualTo(new TopicInterpreter.Reading(TopicHintReading.AS_GIVEN, "haha"));
    }
}
