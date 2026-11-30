package com.pte.scoring.internal.config;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.ProviderGuard;
import com.pte.scoring.internal.vendor.azure.AzureSpeechRestClient;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * The Azure Speech client for the provider the admin bound to pronunciation scoring, rebuilt when the binding changes.
 * With no Azure provider bound, pronunciation scoring fails retryably while content scoring keeps working.
 */
final class AzureSpeechClientSource implements Supplier<AzureSpeechRestClient> {

    private static final String NOT_CONFIGURED = "Azure Speech is not configured";
    private static final String HOST_TEMPLATE = "https://%s.stt.speech.microsoft.com";

    private final AiConnections connections;
    private final AiCallMonitor monitor;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;
    private final AiProviderProperties properties;
    private final Clock clock;
    private volatile AzureSpeechRestClient cached;
    private volatile long cachedRevision = Long.MIN_VALUE;

    AzureSpeechClientSource(AiConnections connections, AiCallMonitor monitor, HttpClient httpClient,
                            JsonMapper jsonMapper, AiProviderProperties properties, Clock clock) {
        this.connections = connections;
        this.monitor = monitor;
        this.httpClient = httpClient;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public AzureSpeechRestClient get() {
        AiBinding binding = connections.resolve(AiFeature.SCORING_AUDIO).orElse(null);
        if (binding == null) {
            monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.FAILED, AiFailureReason.PROVIDER_UNAVAILABLE.name());
            throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, NOT_CONFIGURED);
        }
        if (cached == null || binding.revision() != cachedRevision) {
            synchronized (this) {
                if (cached == null || binding.revision() != cachedRevision) {
                    cached = build(binding.primary());
                    cachedRevision = binding.revision();
                }
            }
        }
        return cached;
    }

    private AzureSpeechRestClient build(AiConnection azure) {
        return new AzureSpeechRestClient(httpClient, jsonMapper, URI.create(HOST_TEMPLATE.formatted(azure.region())),
                azure.apiKey(), Duration.ofMillis(properties.getAzure().getTimeoutMs()),
                ProviderGuard.standard(AzureSpeechRestClient.VENDOR, properties.getRetryMaxAttempts(),
                        properties.getBreakerThreshold(), clock));
    }
}
