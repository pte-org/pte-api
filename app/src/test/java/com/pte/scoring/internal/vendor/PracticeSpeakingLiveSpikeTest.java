package com.pte.scoring.internal.vendor;

import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.azure.AzureSpeechAssessor;
import com.pte.scoring.internal.vendor.azure.ReadAloudScorer;
import com.pte.scoring.internal.vendor.feedback.PracticeFeedbackWriter;
import com.pte.scoring.internal.vendor.gemini.StoredPromptModelClient;
import com.pte.itembank.PromptTexts;
import com.pte.scoring.internal.vendor.speech.SpeechAudioLoader;
import com.pte.scoring.support.SpeakingRubrics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static com.pte.scoring.internal.vendor.SpikeSupport.JSON;
import static com.pte.scoring.internal.vendor.SpikeSupport.azureSpeechClient;
import static com.pte.scoring.internal.vendor.SpikeSupport.env;
import static com.pte.scoring.internal.vendor.SpikeSupport.gatewayModelClient;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Practice Read Aloud end to end as it now runs: Azure hears and scores, then a text model writes the feedback. Each
 * recording in SPIKE_WAVS (comma-separated paths) answers the "Yellow" passage. Needs SCORING_AI_SPIKE=true, the
 * Azure speech key and the gateway model.
 */
@EnabledIfEnvironmentVariable(named = "SCORING_AI_SPIKE", matches = "true")
class PracticeSpeakingLiveSpikeTest {

    private static final String PASSAGE = "Yellow is considered as the most optimistic color. Yet surprisingly, people "
            + "lose their tempers more often in yellow rooms and babies cry more in them.";

    @Test
    void report() throws IOException {
        SpeechAudioLoader loader = mock(SpeechAudioLoader.class);
        ReadAloudScorer scorer = new ReadAloudScorer(loader, new AzureSpeechAssessor(azureSpeechClient()), JSON);
        PracticeFeedbackWriter writer = new PracticeFeedbackWriter(
                new StoredPromptModelClient(gatewayModelClient(), mock(PromptTexts.class)), JSON);
        String language = System.getenv().getOrDefault("SPIKE_LANGUAGE", "vi");
        for (String path : env("SPIKE_WAVS").split(",")) {
            when(loader.load(anyString(), any())).thenReturn(Files.readAllBytes(Path.of(path.strip())));
            AiScoringRequest request = new AiScoringRequest(ScoringConstants.TASK_TYPE_READ_ALOUD,
                    UUID.randomUUID().toString(), PASSAGE, null, null, null, null, null, UUID.randomUUID(),
                    SpeakingRubrics.of(ScoringConstants.TASK_TYPE_READ_ALOUD), UUID.randomUUID());
            try {
                AiScoreResult scored = scorer.score(request);
                AiScoreResult done = FeedbackLanguage.with(language, () -> writer.complete(request, scored));
                System.out.printf("LIVE %s -> item %d, traits %s%n  transcript \"%s\"%n  feedback \"%s\"%n",
                        Path.of(path.strip()).getFileName(), done.rawScore(), done.subScores(), done.transcript(),
                        done.feedback());
            } catch (RuntimeException ex) {
                System.out.printf("LIVE %s -> failed: %s%n", path.strip(), ex.getMessage());
            }
        }
    }
}
