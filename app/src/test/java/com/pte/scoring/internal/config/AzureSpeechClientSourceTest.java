package com.pte.scoring.internal.config;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.scoring.internal.vendor.azure.AzureSpeechRestClient;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exam pronunciation runs on the bound Azure account, then on its backup account; a pinned account runs alone. */
class AzureSpeechClientSourceTest {

    private static final AiConnection MAIN = new AiConnection(null, "Azure", AiProviderKind.AZURE_SPEECH, null,
            "southeastasia", "a1", null);
    private static final AiConnection BACKUP = new AiConnection(null, "Azure 2", AiProviderKind.AZURE_SPEECH, null,
            "eastus", "a2", null);

    private final List<String> reported = new ArrayList<>();

    private AzureSpeechClientSource source(AiConnection backup) {
        AiConnections connections = feature -> feature == AiFeature.SCORING_AUDIO
                ? Optional.of(new AiBinding(feature, MAIN, backup, 1)) : Optional.empty();
        return new AzureSpeechClientSource(connections, (feature, outcome, code) ->
                reported.add(feature + ":" + outcome + ":" + code), HttpClient.newHttpClient(),
                JsonMapper.builder().build(), new AiProviderProperties(), Clock.systemUTC());
    }

    @Test
    void aFailingAccountIsReplacedByItsBackupOnASeparateClient() {
        List<AzureSpeechRestClient> used = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();

        String result = source(BACKUP).run(client -> {
            used.add(client);
            if (calls.getAndIncrement() == 0) {
                throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, "down");
            }
            return "scored";
        });

        assertThat(result).isEqualTo("scored");
        assertThat(used).hasSize(2);
        assertThat(used.get(0)).isNotSameAs(used.get(1));
        assertThat(reported).containsExactly("SCORING_AUDIO:FALLBACK_USED:PROVIDER_UNAVAILABLE");
    }

    @Test
    void aBadRecordingIsNotSentToTheBackup() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> source(BACKUP).run(client -> {
            calls.incrementAndGet();
            throw new AiProviderException(AiFailureReason.AUDIO_UNSUPPORTED, "bad audio");
        })).isInstanceOf(AiProviderException.class);

        assertThat(calls).hasValue(1);
        assertThat(reported).containsExactly("SCORING_AUDIO:FAILED:AUDIO_UNSUPPORTED");
    }

    @Test
    void aPinnedPracticeAccountRunsAloneAndReportsNothing() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> SpeechConnectionScope.run(BACKUP, 1, () -> source(MAIN).run(client -> {
            calls.incrementAndGet();
            throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, "down");
        }))).isInstanceOf(AiProviderException.class);

        assertThat(calls).hasValue(1);
        assertThat(reported).isEmpty();
    }
}
