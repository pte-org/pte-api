package com.pte.scoring.internal.config;

import com.pte.scoring.internal.vendor.ProviderGuard;
import com.pte.scoring.internal.vendor.azure.AzureSpeechAssessor;
import com.pte.scoring.internal.vendor.gemini.BindingStructuredClient;
import com.pte.scoring.internal.vendor.gemini.OpenAiCompatibleStructuredClient;
import com.pte.scoring.internal.vendor.gemini.StoredPromptModelClient;
import com.pte.scoring.internal.vendor.gemini.StructuredModelClient;
import com.pte.itembank.PromptTexts;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

/**
 * Vendor clients for {@code scoring.ai.provider=azure-gemini} (the name is kept for existing env files). The providers
 * come from the admin's AI page (seeded from the environment): transcripts, essays and pictures go to the model bound
 * to content scoring with the shared backup behind it, and pronunciation to the bound Azure Speech provider. Nothing
 * is required at startup; an unbound feature fails its own calls retryably while the others keep working.
 */
@Configuration
@ConditionalOnProperty(name = "scoring.ai.provider", havingValue = "azure-gemini")
public class AzureGeminiProviderConfig {

    private final AiProviderProperties properties;
    private final Clock clock;
    private final HttpClient httpClient;

    public AzureGeminiProviderConfig(AiProviderProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
    }

    @Bean
    public AzureSpeechAssessor azureSpeechAssessor(JsonMapper jsonMapper, AiConnections connections,
                                                   AiCallMonitor monitor) {
        return new AzureSpeechAssessor(
                new AzureSpeechClientSource(connections, monitor, httpClient, jsonMapper, properties, clock));
    }

    @Bean
    public StructuredModelClient scoringModelClient(JsonMapper jsonMapper, PromptTexts prompts,
                                                    AiConnections connections, AiCallMonitor monitor) {
        // Every scoring call goes out with the prompt in use on the AI prompt pages.
        return new StoredPromptModelClient(
                new BindingStructuredClient(connections, monitor, connection -> clientFor(connection, jsonMapper)),
                prompts);
    }

    /** One client per provider and model, each with its own retry budget and breaker. */
    private StructuredModelClient clientFor(AiConnection connection, JsonMapper jsonMapper) {
        return new OpenAiCompatibleStructuredClient(httpClient, jsonMapper, connection.baseUrl(), connection.apiKey(),
                connection.model(), Duration.ofMillis(properties.getGateway().getTimeoutMs()),
                ProviderGuard.standard(OpenAiCompatibleStructuredClient.VENDOR + " " + connection.providerName(),
                        properties.getRetryMaxAttempts(), properties.getBreakerThreshold(), clock));
    }
}
