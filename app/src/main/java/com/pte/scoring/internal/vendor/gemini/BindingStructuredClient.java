package com.pte.scoring.internal.vendor.gemini;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiJobBudget;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.ProviderFailures;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.shared.ai.AiProviderKind;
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
 * The scoring model the admin bound to {@link AiFeature#SCORING_TEXT}, then that feature's backup when the main
 * provider fails for its own reasons (outage, timeout, rate limit, refused key). Practice speaking pinned to a model
 * ({@link SpeechConnectionScope}) uses that model alone: its router handles the fallback. A blocked or malformed answer is not sent
 * elsewhere. The answer carries the model that served it, so {@code ai_model} names the backup when it scored.
 */
public class BindingStructuredClient implements StructuredModelClient {

    private static final Logger LOG = LoggerFactory.getLogger(BindingStructuredClient.class);
    private static final String NOT_CONFIGURED = "Scoring model is not configured";
    /** Of the job's time left, what the main model may use when a backup waits behind it. */
    static final double PRIMARY_SHARE = 0.5;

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
        SpeechConnectionScope.Pinned pinned = SpeechConnectionScope.pinned(AiProviderKind.OPENAI_COMPATIBLE).orElse(null);
        if (pinned != null) {
            return client(pinned.connection(), pinned.revision()).generate(request);
        }
        AiFeature feature = PracticeScoringScope.pick(connections, AiFeature.SCORING_TEXT,
                AiFeature.PRACTICE_SCORING_TEXT);
        AiBinding binding = connections.resolve(feature).orElseThrow(
                () -> new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, NOT_CONFIGURED));
        try {
            StructuredModelClient primary = client(binding.primary(), binding.revision());
            GeminiResponse response = binding.hasBackup()
                    ? AiJobBudget.share(PRIMARY_SHARE, () -> primary.generate(request))
                    : primary.generate(request);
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
        return ProviderFailures.backupWorthy(reason);
    }

    private static String reasonName(AiProviderException failure) {
        return ProviderFailures.reasonName(failure);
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
