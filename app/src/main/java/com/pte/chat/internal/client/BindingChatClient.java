package com.pte.chat.internal.client;

import com.pte.chat.internal.constant.ChatConstants;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The chat provider the admin bound, tried once, then the shared backup once when the failure is the provider's
 * (timeout, network, rate limit, outage, refused key) or the answer came back malformed: a model now and then ignores
 * the JSON format, and asking another one usually gets a usable answer. A blocked answer is not retried elsewhere. It
 * is still one student message: the service charges and refunds exactly as before. Clients are rebuilt when the
 * binding revision moves.
 */
public final class BindingChatClient implements ChatAiClient {

    private static final Logger LOG = LoggerFactory.getLogger(BindingChatClient.class);
    private static final Set<ChatAiFailureReason> BACKUP_WORTHY = EnumSet.of(ChatAiFailureReason.TIMEOUT,
            ChatAiFailureReason.NETWORK_ERROR, ChatAiFailureReason.RATE_LIMITED, ChatAiFailureReason.UNAVAILABLE,
            ChatAiFailureReason.AUTH_FAILED, ChatAiFailureReason.INVALID_RESPONSE);

    private final AiConnections connections;
    private final AiCallMonitor monitor;
    private final Function<AiConnection, ChatAiClient> factory;
    private final Map<String, ChatAiClient> clients = new ConcurrentHashMap<>();
    private volatile long cachedRevision = Long.MIN_VALUE;

    public BindingChatClient(AiConnections connections, AiCallMonitor monitor,
                             Function<AiConnection, ChatAiClient> factory) {
        this.connections = connections;
        this.monitor = monitor;
        this.factory = factory;
    }

    @Override
    public ChatAiAnswer generate(String systemInstruction, List<ChatTurn> history, String userMessage) {
        AiBinding binding = connections.resolve(AiFeature.CHAT).orElseThrow(
                () -> new ChatAiException(ChatAiFailureReason.UNAVAILABLE, ChatConstants.PROVIDER_NOT_CONFIGURED_MESSAGE));
        try {
            ChatAiAnswer answer = client(binding.primary(), binding.revision())
                    .generate(systemInstruction, history, userMessage);
            monitor.record(AiFeature.CHAT, AiCallMonitor.Outcome.OK, null);
            return answer;
        } catch (ChatAiException failure) {
            if (!binding.hasBackup() || !BACKUP_WORTHY.contains(failure.reason())) {
                monitor.record(AiFeature.CHAT, AiCallMonitor.Outcome.FAILED, failure.reason().name());
                throw failure;
            }
            LOG.warn("Chat provider failed, using the backup: provider={}, reason={}",
                    binding.primary().providerName(), failure.reason());
            try {
                ChatAiAnswer answer = client(binding.backup(), binding.revision())
                        .generate(systemInstruction, history, userMessage);
                monitor.record(AiFeature.CHAT, AiCallMonitor.Outcome.FALLBACK_USED, failure.reason().name());
                return answer;
            } catch (ChatAiException backupFailure) {
                monitor.record(AiFeature.CHAT, AiCallMonitor.Outcome.FAILED, backupFailure.reason().name());
                throw backupFailure;
            }
        }
    }

    private ChatAiClient client(AiConnection connection, long revision) {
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
