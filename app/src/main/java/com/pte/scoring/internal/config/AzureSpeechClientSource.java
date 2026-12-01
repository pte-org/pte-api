package com.pte.scoring.internal.config;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.ProviderFailures;
import com.pte.scoring.internal.vendor.ProviderGuard;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.scoring.internal.vendor.azure.AzureSpeechCalls;
import com.pte.scoring.internal.vendor.azure.AzureSpeechRestClient;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Runs Azure Speech work on the account the admin bound to exam pronunciation, then on its backup account when the
 * bound one fails for its own reasons. Each account has its own client and guard, so a dead account does not trip
 * the backup's breaker. Practice speaking pinned to an Azure account ({@link SpeechConnectionScope}) runs on that
 * account alone: its router handles the fallback and the report.
 */
final class AzureSpeechClientSource implements AzureSpeechCalls {

    private static final Logger LOG = LoggerFactory.getLogger(AzureSpeechClientSource.class);
    private static final String NOT_CONFIGURED = "Azure Speech is not configured";
    private static final String HOST_TEMPLATE = "https://%s.stt.speech.microsoft.com";
    private static final char KEY_SEPARATOR = '\u0000';

    private final AiConnections connections;
    private final AiCallMonitor monitor;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;
    private final AiProviderProperties properties;
    private final Clock clock;
    private final Map<String, AzureSpeechRestClient> clients = new ConcurrentHashMap<>();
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
    public <T> T run(Function<AzureSpeechRestClient, T> work) {
        SpeechConnectionScope.Pinned pinned = SpeechConnectionScope.pinned(AiProviderKind.AZURE_SPEECH).orElse(null);
        if (pinned != null) {
            return work.apply(client(pinned.connection(), pinned.revision()));
        }
        AiBinding binding = connections.resolve(AiFeature.SCORING_AUDIO).orElse(null);
        if (binding == null) {
            monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                    AiFailureReason.PROVIDER_UNAVAILABLE.name());
            throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, NOT_CONFIGURED);
        }
        try {
            T result = work.apply(client(binding.primary(), binding.revision()));
            monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.OK, null);
            return result;
        } catch (AiProviderException failure) {
            if (!binding.hasBackup() || !ProviderFailures.backupWorthy(failure.getReason())) {
                monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                        ProviderFailures.reasonName(failure));
                throw failure;
            }
            LOG.warn("Azure Speech failed, using the backup account: provider={}, reason={}",
                    binding.primary().providerName(), ProviderFailures.reasonName(failure));
            return onBackup(binding, work, failure);
        }
    }

    private <T> T onBackup(AiBinding binding, Function<AzureSpeechRestClient, T> work, AiProviderException mainFailure) {
        try {
            T result = work.apply(client(binding.backup(), binding.revision()));
            monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.FALLBACK_USED,
                    ProviderFailures.reasonName(mainFailure));
            return result;
        } catch (AiProviderException backupFailure) {
            monitor.record(AiFeature.SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                    ProviderFailures.reasonName(backupFailure));
            throw backupFailure;
        }
    }

    private AzureSpeechRestClient client(AiConnection azure, long revision) {
        if (revision != cachedRevision) {
            synchronized (this) {
                if (revision != cachedRevision) {
                    clients.clear();
                    cachedRevision = revision;
                }
            }
        }
        return clients.computeIfAbsent(azure.providerName() + KEY_SEPARATOR + azure.region(), ignored -> build(azure));
    }

    private AzureSpeechRestClient build(AiConnection azure) {
        return new AzureSpeechRestClient(httpClient, jsonMapper, URI.create(HOST_TEMPLATE.formatted(azure.region())),
                azure.apiKey(), Duration.ofMillis(properties.getAzure().getTimeoutMs()),
                ProviderGuard.standard(AzureSpeechRestClient.VENDOR, properties.getRetryMaxAttempts(),
                        properties.getBreakerThreshold(), clock));
    }
}
