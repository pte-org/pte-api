package com.pte.chat.support;

import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-compatible {@code /chat/completions} bodies for {@link FakeChatProviderServer}, shaped the way the AI
 * gateway answers.
 */
public final class ChatProviderResponses {

    public static final String SERVED_MODEL = "Capstone-served";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ChatProviderResponses() {
    }

    /** A valid on-topic answer: finish stop, 11 tokens in, 22 out, no reasoning. */
    public static String onTopic(String markdown) {
        return modelText(JSON.writeValueAsString(output(true, markdown)), "stop", 11, 22);
    }

    /** A valid off-topic verdict (empty markdown), still billed 11 in / 5 out. */
    public static String offTopic() {
        return modelText(JSON.writeValueAsString(output(false, "")), "stop", 11, 5);
    }

    /** Cut off by the token cap: the real client treats it as truncated whatever the text says. */
    public static String maxTokens() {
        return modelText("{\"is_on_topic\":true,\"markdown_content\":\"cut", "length", 11, 800);
    }

    /** HTTP 200 and finish stop, but the model's text is not the JSON object the prompt demands. */
    public static String brokenModelText() {
        return modelText("this is {not valid json", "stop", 11, 22);
    }

    private static Map<String, Object> output(boolean onTopic, String markdown) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("is_on_topic", onTopic);
        output.put("markdown_content", markdown);
        return output;
    }

    private static String modelText(String text, String finishReason, int tokensIn, int tokensOut) {
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("message", Map.of("role", "assistant", "content", text));
        choice.put("finish_reason", finishReason);
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("prompt_tokens", tokensIn);
        usage.put("completion_tokens", tokensOut);
        usage.put("total_tokens", tokensIn + tokensOut);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", SERVED_MODEL);
        body.put("choices", List.of(choice));
        body.put("usage", usage);
        return JSON.writeValueAsString(body);
    }
}
