package com.pte.chat.internal.config;

import com.pte.chat.internal.client.BindingChatClient;
import com.pte.chat.internal.client.ChatAiClient;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.chat.internal.client.OpenAiChatClient;
import com.pte.chat.internal.constant.ChatConstants;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

/** Uses the question-generation endpoint without coupling chat to itembank internals. */
@Configuration
@ConditionalOnProperty(name = ChatConstants.PROPERTY_ENABLED, havingValue = "true")
public class ChatOpenAiConfig {

    /** The chat client every message uses: the admin's provider and model, then the shared backup. */
    @Bean
    ChatAiClient chatAiClient(ChatAiProperties properties, JsonMapper jsonMapper, AiConnections connections,
                              AiCallMonitor monitor) {
        return new BindingChatClient(connections, monitor,
                connection -> clientFor(properties, connection, jsonMapper));
    }

    static OpenAiChatClient clientFor(ChatAiProperties properties, AiConnection connection, JsonMapper jsonMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        return new OpenAiChatClient(httpClient, jsonMapper, URI.create(connection.baseUrl().strip()),
                connection.apiKey(), connection.model(), properties.getTemperature(), properties.getMaxTokens(),
                Duration.ofMillis(properties.getReadTimeoutMs()));
    }

    /** The deployment's client, built from {@code chat.ai.*} alone (live prompt suite and config tests). */
    OpenAiChatClient openAiChatClient(ChatAiProperties properties, JsonMapper jsonMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        return new OpenAiChatClient(httpClient, jsonMapper, URI.create(properties.getBaseUrl().strip()),
                properties.getApiKey(), properties.getModel(), properties.getTemperature(),
                properties.getMaxTokens(), Duration.ofMillis(properties.getReadTimeoutMs()));
    }
}
