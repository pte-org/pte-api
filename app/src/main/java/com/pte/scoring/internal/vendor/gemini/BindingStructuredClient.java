package com.pte.scoring.internal.vendor.gemini;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.PracticeScoringScope;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The scoring model the admin bound to {@link AiFeature#SCORING_TEXT}, then the shared backup when the main provider
 * fails for its own reasons (outage, timeout, rate limit, refused key). A blocked or malformed answer is not sent
 * elsewhere. The answer carries the model that served it, so {@code ai_model} names the backup when it scored.
 */
public class BindingStructuredClient implements StructuredModelClient {

    private static final Logger LOG = LoggerFactory.getLogger(BindingStructuredClient.class);
    private static final String NOT_CONFIGURED = "Scoring model is not configured";

    private final AiConnections connections;
    private final AiCallMonitor monitor;
    private final Function<AiConnection, StructuredModelClient> factory;
    private final Map<String, StructuredModelClient> clients = new ConcurrentHashMap<>();
    private volatile long cachedRevision = Long.MIN_VALUE;

    public BindingStructuredClient(AiConnections connections, AiCallMonitor monitor,
                                   Function<AiConnection, StructuredModelClient> factory) {
        this.connections = connections;
        this.monitor = monitor;
        this.factory = factory;
    }

    @Override
    public GeminiResponse generate(GeminiRequest request) {
        AiFeature feature = PracticeScoringScope.pick(connections, AiFeature.SCORING_TEXT,
                AiFeature.PRACTICE_SCORING_TEXT);
        AiBinding binding = connections.resolve(feature).orElseThrow(
                () -> new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, NOT_CONFIGURED));
        try {
            GeminiResponse response = client(binding.primary(), binding.revision()).generate(request);
            monitor.record(feature, AiCallMonitor.Outcome.OK, null);
            return response;
        } catch (AiProviderException failure) {
            if (!binding.hasBackup() || !backupWorthy(failure.getReason())) {
                monitor.record(feature, AiCallMonitor.Outcome.FAILED, reasonName(failure));
                throw failure;
            }
            LOG.warn("Scoring model failed, using the backup: provider={}, reason={}",
                    binding.primary().providerName(), reasonName(failure));
            try {
                GeminiResponse response = client(binding.backup(), binding.revision()).generate(request);
                monitor.record(feature, AiCallMonitor.Outcome.FALLBACK_USED, reasonName(failure));
                return response;
            } catch (AiProviderException backupFailure) {
                monitor.record(feature, AiCallMonitor.Outcome.FAILED, reasonName(backupFailure));
                throw backupFailure;
            }
        }
    }

    static boolean backupWorthy(AiFailureReason reason) {
        return reason != null && (reason.isTransient() || reason == AiFailureReason.PROVIDER_AUTH_FAILED)
                && reason != AiFailureReason.AI_DISABLED;
    }

    private static String reasonName(AiProviderException failure) {
        return failure.getReason() == null ? AiFailureReason.INTERNAL_ERROR.name() : failure.getReason().name();
    }

    private StructuredModelClient client(AiConnection connection, long revision) {
        if (revision != cachedRevision) {
            synchronized (this) {
                if (revision != cachedRevision) {
                    clients.clear();
                    cachedRevision = revision;
                }
            }
        }
        return clients.computeIfAbsent(connection.providerName() + '\u0000' + connection.model(),
                ignored -> factory.apply(connection));
    }
}
