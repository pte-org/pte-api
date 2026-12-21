package com.pte.chat.internal.client;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BindingChatClientTest {

    private static final AiConnection MAIN = connection("Capstone", "Capstone");
    private static final AiConnection BACKUP = connection("Backup", "combo");

    private final AtomicReference<AiBinding> binding = new AtomicReference<>();
    private final Map<String, ChatAiClient> behaviour = new HashMap<>();
    private final List<String> built = new ArrayList<>();
    private final List<AiCallMonitor.Outcome> outcomes = new ArrayList<>();
    private final BindingChatClient client = new BindingChatClient(feature -> Optional.ofNullable(binding.get()),
            (feature, outcome, code) -> outcomes.add(outcome), connection -> {
                built.add(connection.model());
                return behaviour.get(connection.providerName());
            });

    private static AiConnection connection(String name, String model) {
        return new AiConnection(null, name, AiProviderKind.OPENAI_COMPATIBLE, "https://" + name + ".example", null,
                "k", model);
    }

    private static ChatAiClient answering(String model) {
        return (system, history, message) -> new ChatAiAnswer(true, "hi", ChatAiUsage.NONE, model);
    }

    private static ChatAiClient failing(ChatAiFailureReason reason) {
        return (system, history, message) -> {
            throw new ChatAiException(reason, "failed");
        };
    }

    @Test
    void aProviderOutageIsAnsweredByTheBackup() {
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, BACKUP, 1));
        behaviour.put("Capstone", failing(ChatAiFailureReason.UNAVAILABLE));
        behaviour.put("Backup", answering("combo"));

        assertThat(client.generate("s", List.of(), "q").model()).isEqualTo("combo");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FALLBACK_USED);
    }

    @Test
    void aMalformedAnswerIsAskedOfTheBackup() {
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, BACKUP, 1));
        behaviour.put("Capstone", failing(ChatAiFailureReason.INVALID_RESPONSE));
        behaviour.put("Backup", answering("combo"));

        assertThat(client.generate("s", List.of(), "q").model()).isEqualTo("combo");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FALLBACK_USED);
    }

    @Test
    void aMalformedAnswerFromTheBackupTooIsReturnedAsTheFailure() {
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, BACKUP, 1));
        behaviour.put("Capstone", failing(ChatAiFailureReason.INVALID_RESPONSE));
        behaviour.put("Backup", failing(ChatAiFailureReason.INVALID_RESPONSE));

        assertThatThrownBy(() -> client.generate("s", List.of(), "q"))
                .isInstanceOfSatisfying(ChatAiException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(ChatAiFailureReason.INVALID_RESPONSE));
        assertThat(built).containsExactly("Capstone", "combo");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FAILED);
    }

    @Test
    void aBlockedAnswerIsNotSentToTheBackup() {
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, BACKUP, 1));
        behaviour.put("Capstone", failing(ChatAiFailureReason.CONTENT_BLOCKED));
        behaviour.put("Backup", answering("combo"));

        assertThatThrownBy(() -> client.generate("s", List.of(), "q")).isInstanceOf(ChatAiException.class);
        assertThat(built).containsExactly("Capstone");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FAILED);
    }

    @Test
    void withoutABackupTheFailureIsReturnedAsBefore() {
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, null, 1));
        behaviour.put("Capstone", failing(ChatAiFailureReason.TIMEOUT));

        assertThatThrownBy(() -> client.generate("s", List.of(), "q"))
                .isInstanceOfSatisfying(ChatAiException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(ChatAiFailureReason.TIMEOUT));
    }

    @Test
    void aNewRevisionBuildsANewClientSoAChangedModelIsUsedAtOnce() {
        behaviour.put("Capstone", answering("Capstone"));
        binding.set(new AiBinding(AiFeature.CHAT, MAIN, null, 1));
        client.generate("s", List.of(), "q");
        client.generate("s", List.of(), "q");
        binding.set(new AiBinding(AiFeature.CHAT, MAIN.withModel("new-model"), null, 2));

        client.generate("s", List.of(), "q");

        assertThat(built).containsExactly("Capstone", "new-model");
    }

    @Test
    void anUnboundChatFailsAsUnavailable() {
        assertThatThrownBy(() -> client.generate("s", List.of(), "q"))
                .isInstanceOfSatisfying(ChatAiException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(ChatAiFailureReason.UNAVAILABLE));
    }
}
