package com.pte.itembank.internal.generation.llm;

import com.pte.itembank.internal.generation.stop.GenerationStop;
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
 * The generation transport the admin configures: every call resolves its feature's binding (generator, reviewer or
 * picture), sends it to the main provider and, when that provider gives up, to the shared backup. Gateways are cached
 * per binding revision, so a saved change (new key, URL or model) is used by the next call and old clients are dropped.
 * The model that actually answered is kept for the item's provenance ({@link AnsweredModels}).
 */
public class BindingLlmGateway implements LlmGateway {

    private static final Logger LOG = LoggerFactory.getLogger(BindingLlmGateway.class);

    private final AiConnections connections;
    private final AiCallMonitor monitor;
    private final Function<AiConnection, LlmGateway> factory;
    private final Map<String, LlmGateway> gateways = new ConcurrentHashMap<>();
    private volatile long cachedRevision = Long.MIN_VALUE;

    public BindingLlmGateway(AiConnections connections, AiCallMonitor monitor,
                             Function<AiConnection, LlmGateway> factory) {
        this.connections = connections;
        this.monitor = monitor;
        this.factory = factory;
    }

    @Override
    public String completeJson(LlmRole role, String systemPrompt, String userPrompt) {
        return call(featureOf(role), gateway -> gateway.completeJson(role, systemPrompt, userPrompt));
    }

    @Override
    public String completeJsonUnstreamed(LlmRole role, String systemPrompt, String userPrompt) {
        return call(featureOf(role), gateway -> gateway.completeJsonUnstreamed(role, systemPrompt, userPrompt));
    }

    @Override
    public String completeJsonWithImage(LlmRole role, String systemPrompt, String userPrompt, String mimeType,
                                        byte[] image) {
        return call(featureOf(role),
                gateway -> gateway.completeJsonWithImage(role, systemPrompt, userPrompt, mimeType, image));
    }

    @Override
    public byte[] generateImage(String prompt) {
        return call(AiFeature.GENERATION_PICTURE, gateway -> gateway.generateImage(prompt));
    }

    private <T> T call(AiFeature feature, Function<LlmGateway, T> work) {
        AiBinding binding = connections.resolve(feature)
                .orElseThrow(() -> new LlmProviderException(LlmFailureType.UNAVAILABLE));
        try {
            T result = work.apply(gatewayFor(binding.primary(), binding.revision()));
            answered(feature, binding.primary(), AiCallMonitor.Outcome.OK, null);
            return result;
        } catch (LlmProviderException failure) {
            GenerationStop.throwIfRequested(); // a stopped job asks nobody else
            if (!binding.hasBackup()) {
                monitor.record(feature, AiCallMonitor.Outcome.FAILED, failure.getType().code());
                throw failure;
            }
            LOG.warn("Generation provider failed, using the backup: feature={}, provider={}, code={}", feature,
                    binding.primary().providerName(), failure.getMessage());
            try {
                T result = work.apply(gatewayFor(binding.backup(), binding.revision()));
                answered(feature, binding.backup(), AiCallMonitor.Outcome.FALLBACK_USED, failure.getType().code());
                return result;
            } catch (LlmProviderException backupFailure) {
                monitor.record(feature, AiCallMonitor.Outcome.FAILED, backupFailure.getType().code());
                throw backupFailure;
            }
        }
    }

    private void answered(AiFeature feature, AiConnection connection, AiCallMonitor.Outcome outcome, String code) {
        AnsweredModels.record(feature, connection.model());
        monitor.record(feature, outcome, code);
    }

    private LlmGateway gatewayFor(AiConnection connection, long revision) {
        if (revision != cachedRevision) {
            synchronized (this) {
                if (revision != cachedRevision) {
                    gateways.clear();
                    cachedRevision = revision;
                }
            }
        }
        return gateways.computeIfAbsent(connection.providerName() + '\u0000' + connection.model(),
                ignored -> factory.apply(connection));
    }

    private static AiFeature featureOf(LlmRole role) {
        return role == LlmRole.GENERATOR ? AiFeature.GENERATION_GENERATOR : AiFeature.GENERATION_REVIEWER;
    }
}
