package com.pte.scoring.internal.vendor;

import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.azure.AzureSpeechAssessor;
import com.pte.scoring.internal.vendor.azure.ReadAloudScorer;
import com.pte.scoring.internal.vendor.azure.RepeatSentenceScorer;
import com.pte.scoring.internal.vendor.speech.SpeechAudioLoader;
import com.pte.scoring.support.SpeakingRubrics;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import java.util.UUID;

import static com.pte.scoring.internal.vendor.SpikeSupport.JSON;
import static com.pte.scoring.internal.vendor.SpikeSupport.azureSpeechClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Live check of the practice bug "a silent recording scored 95" against the exam scoring path: Azure pronunciation
 * assessment with a 12 s recording that has no speech. Needs SCORING_AI_SPIKE=true and the Azure speech key.
 */
@EnabledIfEnvironmentVariable(named = "SCORING_AI_SPIKE", matches = "true")
class SilentRecordingAzureSpikeTest {

    private static final String PASSAGE = "Yellow is considered as the most optimistic color. Yet surprisingly, people "
            + "lose their tempers more often in yellow rooms and babies cry more in them.";
    private static final String SENTENCE = "The library will be closed during the public holiday.";
    private static final int SAMPLE_RATE = 16_000;
    private static final int SECONDS = 12;

    private final UUID tenant = UUID.randomUUID();
    private final AzureSpeechAssessor assessor = new AzureSpeechAssessor(azureSpeechClient());
    private final SpeechAudioLoader loader = mock(SpeechAudioLoader.class);

    /** Peak amplitude: 0 is digital silence, 146 is room noise at about -47 dBFS. */
    @ParameterizedTest
    @ValueSource(ints = {0, 146})
    void readAloudScoresZero(int peak) {
        when(loader.load(anyString(), any())).thenReturn(noise(peak));
        AiScoreResult result = new ReadAloudScorer(loader, assessor, JSON).score(request(
                ScoringConstants.TASK_TYPE_READ_ALOUD, PASSAGE, null));
        report("RA peak " + peak, result);
        assertThat(result.rawScore()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 146})
    void repeatSentenceScoresZero(int peak) {
        when(loader.load(anyString(), any())).thenReturn(noise(peak));
        AiScoreResult result = new RepeatSentenceScorer(loader, assessor, JSON).score(request(
                ScoringConstants.TASK_TYPE_REPEAT_SENTENCE, null, SENTENCE));
        report("RS peak " + peak, result);
        assertThat(result.rawScore()).isZero();
    }

    private AiScoringRequest request(String taskType, String promptText, String reference) {
        return new AiScoringRequest(taskType, UUID.randomUUID().toString(), promptText, reference, null, null, null,
                null, tenant, SpeakingRubrics.of(taskType), UUID.randomUUID());
    }

    private static void report(String label, AiScoreResult result) {
        System.out.printf("%s -> item %d, traits %s, transcript \"%s\"%n", label, result.rawScore(),
                result.subScores(), result.transcript());
    }

    private static byte[] noise(int peak) {
        Random random = new Random(42);
        byte[] pcm = new byte[SAMPLE_RATE * 2 * SECONDS];
        for (int i = 0; i < pcm.length / 2; i++) {
            short sample = (short) (peak == 0 ? 0 : random.nextInt(2 * peak + 1) - peak);
            pcm[2 * i] = (byte) sample;
            pcm[2 * i + 1] = (byte) (sample >> 8);
        }
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(pcm), format, pcm.length / 2)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
