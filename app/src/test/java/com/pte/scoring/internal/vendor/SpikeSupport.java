package com.pte.scoring.internal.vendor;

import com.pte.scoring.internal.vendor.azure.AzureSpeechRestClient;
import com.pte.scoring.internal.vendor.gemini.OpenAiCompatibleStructuredClient;
import com.pte.scoring.internal.vendor.gemini.StructuredModelClient;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

/** What the real-vendor spike tests share: one HTTP stack, the vendor endpoints and the env-var keys. */
final class SpikeSupport {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** The scoring model the spikes measure: the AI gateway's, as in production. */
    static final String GATEWAY_MODEL = System.getenv().getOrDefault("AI_GATEWAY_MODEL", "Capstone");

    private SpikeSupport() {
    }

    static AzureSpeechRestClient azureSpeechClient() {
        return new AzureSpeechRestClient(HTTP, JSON,
                URI.create("https://" + env("SCORING_AI_AZURE_SPEECH_REGION") + ".stt.speech.microsoft.com"),
                env("SCORING_AI_AZURE_SPEECH_KEY"), TIMEOUT);
    }

    /** The text scoring client production builds, minus retries, so a spike sees every raw failure. */
    static StructuredModelClient gatewayModelClient() {
        return new OpenAiCompatibleStructuredClient(HTTP, JSON, env("AI_GATEWAY_BASE_URL"), env("AI_GATEWAY_API_KEY"),
                GATEWAY_MODEL, TIMEOUT, ProviderGuard.passThrough(OpenAiCompatibleStructuredClient.VENDOR));
    }

    static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Spike needs env var " + name);
        }
        return value;
    }
}
