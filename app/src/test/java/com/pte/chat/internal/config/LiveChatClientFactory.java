package com.pte.chat.internal.config;

import com.pte.chat.internal.client.OpenAiChatClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds the production {@link OpenAiChatClient} for the opt-in live prompt suite by calling the real
 * {@link ChatOpenAiConfig} bean method after the production {@link ChatAiPropertiesValidator}. Lives in this
 * package because that method is package-private. The caller supplies the key, model and gateway address; every
 * other setting keeps its {@link ChatAiProperties} default.
 */
public final class LiveChatClientFactory {

    private LiveChatClientFactory() {
    }

    public static ChatAiProperties properties(String apiKey, String model, String baseUrl) {
        ChatAiProperties properties = new ChatAiProperties();
        properties.setEnabled(true);
        properties.setApiKey(apiKey);
        properties.setModel(model);
        properties.setBaseUrl(baseUrl);
        return properties;
    }

    /** @throws IllegalStateException when the settings fail validation */
    public static OpenAiChatClient create(ChatAiProperties properties) {
        ChatAiPropertiesValidator.requireValid(properties);
        return new ChatOpenAiConfig().openAiChatClient(properties, JsonMapper.builder().build());
    }
}
