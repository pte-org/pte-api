package com.pte.scoring.internal.vendor.gemini;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BindingStructuredClientTest {

    private static final AiConnection MAIN = connection("Capstone", "Capstone");
    private static final AiConnection BACKUP = connection("Backup", "combo");
    private static final GeminiRequest REQUEST = new GeminiRequest("system", "essay", Map.of(), List.of());

    private final Map<String, StructuredModelClient> behaviour = new HashMap<>();
    private final List<AiCallMonitor.Outcome> outcomes = new ArrayList<>();

    private static AiConnection connection(String name, String model) {
        return new AiConnection(null, name, AiProviderKind.OPENAI_COMPATIBLE, "https://" + name + ".example", null,
                "k", model);
    }

    private BindingStructuredClient client(AiConnection backup) {
        AiBinding binding = new AiBinding(AiFeature.SCORING_TEXT, MAIN, backup, 1);
        return new BindingStructuredClient(feature -> Optional.of(binding),
                (feature, outcome, code) -> outcomes.add(outcome), connection -> behaviour.get(connection.providerName()));
    }

    private static StructuredModelClient servedBy(String model) {
        return request -> new GeminiResponse(JsonMapper.builder().build().createObjectNode(), model);
    }

    private static StructuredModelClient failing(AiFailureReason reason) {
        return request -> {
            throw new AiProviderException(reason, "failed");
        };
    }

    @Test
    void aScoreFromTheBackupNamesTheBackupModel() {
        behaviour.put("Capstone", failing(AiFailureReason.PROVIDER_UNAVAILABLE));
        behaviour.put("Backup", servedBy("combo-served"));

        assertThat(client(BACKUP).generate(REQUEST).modelVersion()).isEqualTo("combo-served");
        assertThat(outcomes).containsExactly(AiCallMonitor.Outcome.FALLBACK_USED);
    }

    @Test
    void aRefusedKeyAlsoFallsBackButABadAnswerDoesNot() {
        behaviour.put("Backup", servedBy("combo"));
        behaviour.put("Capstone", failing(AiFailureReason.PROVIDER_AUTH_FAILED));
        assertThat(client(BACKUP).generate(REQUEST).modelVersion()).isEqualTo("combo");

        behaviour.put("Capstone", failing(AiFailureReason.PROVIDER_RESPONSE_INVALID));
        assertThatThrownBy(() -> client(BACKUP).generate(REQUEST)).isInstanceOf(AiProviderException.class);
    }

    @Test
    void withoutABackupTheFailureIsUnchanged() {
        behaviour.put("Capstone", failing(AiFailureReason.PROVIDER_TIMEOUT));

        assertThatThrownBy(() -> client(null).generate(REQUEST))
                .isInstanceOfSatisfying(AiProviderException.class,
                        ex -> assertThat(ex.getReason()).isEqualTo(AiFailureReason.PROVIDER_TIMEOUT));
    }

    @Test
    void anUnboundScoringModelFailsRetryably() {
        BindingStructuredClient unbound = new BindingStructuredClient(feature -> Optional.empty(),
                (feature, outcome, code) -> { }, connection -> null);

        assertThatThrownBy(() -> unbound.generate(REQUEST))
                .isInstanceOfSatisfying(AiProviderException.class,
                        ex -> assertThat(ex.getReason().isTransient()).isTrue());
    }
}
