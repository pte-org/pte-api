package com.pte.itembank.internal.generation.llm;

import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The body of one chat completion asking for a JSON object, as the provider expects it. */
final class ChatRequestBody {

    private ChatRequestBody() {
    }

    static String of(JsonMapper jsonMapper, QuestionGenerationProperties.Llm llm, String model, double temperature,
                     String systemPrompt, Object userContent, boolean streamed) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("temperature", temperature);
        // 0 = no cap: reasoning models spend their token allowance on thinking and can return an empty answer.
        if (llm.getMaxTokens() > 0) {
            request.put("max_tokens", llm.getMaxTokens());
        }
        // The 9router combo models stream (text/event-stream) unless told otherwise; unwatched calls read one body.
        request.put("stream", streamed);
        if (streamed) {
            // Without this a stream carries no token counts, and the AI overview could not show what was spent.
            request.put("stream_options", Map.of("include_usage", true));
        }
        request.put("response_format", Map.of("type", "json_object"));
        request.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userContent)));
        return jsonMapper.writeValueAsString(request);
    }
}
