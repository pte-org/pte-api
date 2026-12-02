package com.pte.scoring.internal.rubric.speech;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.catalog.AzureBandMappingCatalog;
import com.pte.scoring.internal.rubric.catalog.RubricCatalogImpl;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.RubricTraits;
import com.pte.scoring.rubric.TaskRubric;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Parity gate of phase 2: a version without its own thresholds bands Pronunciation, Oral Fluency and Repeat Sentence
 * Content exactly as before; a version with its own thresholds bands with them.
 */
class VersionThresholdsTest {

    private static final RubricCatalog CATALOG = new RubricCatalogImpl();
    private static final String RS = "REPEAT_SENTENCE";
    private static final String TABLE = String.valueOf(RubricConstants.AZURE_BAND_MAPPING_VERSION_1);

    @Test
    void untouchedVersionsBandAzureScoresWithTheCatalogTable() {
        AzureBandMapping table = AzureBandMappingCatalog.find(TABLE).orElseThrow();
        AzureBandMapping used = SpeechBands.mappingOf(rubric(Map.of(), Map.of()));
        assertThat(used).isSameAs(table);
        for (double score = 0; score <= 100; score += 0.5) {
            assertThat(used.pronunciationBand(score)).isEqualTo(table.pronunciationBand(score));
            assertThat(used.oralFluencyBand(score, null)).isEqualTo(table.oralFluencyBand(score, null));
            assertThat(used.oralFluencyBand(score, 100 - score)).isEqualTo(table.oralFluencyBand(score, 100 - score));
        }
    }

    @Test
    void aVersionWithItsOwnAzureThresholdsReachesItsAddedLevel() {
        AzureBandMapping used = SpeechBands.mappingOf(rubric(Map.of(),
                Map.of(RubricTraits.PRONUNCIATION, List.of(30, 45, 60, 75, 90, 95))));
        AzureBandMapping table = AzureBandMappingCatalog.find(TABLE).orElseThrow();

        assertThat(used.pronunciationBand(96.0)).isEqualTo(6);
        assertThat(used.pronunciationBand(92.0)).isEqualTo(5);
        assertThat(used.oralFluencyBand(96.0, null)).isEqualTo(table.oralFluencyBand(96.0, null));
    }

    @Test
    void untouchedVersionsBandRepeatSentenceContentAsBefore() {
        for (int total = 1; total <= 30; total++) {
            String sentence = sentence(total);
            for (int inSequence = 0; inSequence <= total; inSequence++) {
                String heard = sentence(inSequence);
                int expected = previousBand(inSequence, total);
                assertThat(RepeatSentenceContent.measure(sentence, heard, List.of()).band())
                        .as(inSequence + "/" + total).isEqualTo(expected);
                assertThat(RepeatSentenceContent.measure(sentence, heard).band()).isEqualTo(expected);
            }
        }
    }

    @Test
    void aVersionWithItsOwnSharesBandsWithThem() {
        List<Integer> shares = List.of(0, 40, 80, 100);
        String sentence = sentence(10);
        assertThat(RepeatSentenceContent.measure(sentence, sentence(3), shares).band()).isEqualTo(1);
        assertThat(RepeatSentenceContent.measure(sentence, sentence(4), shares).band()).isEqualTo(2);
        assertThat(RepeatSentenceContent.measure(sentence, sentence(8), shares).band()).isEqualTo(3);
        assertThat(RepeatSentenceContent.measure(sentence, sentence(10), shares).band()).isEqualTo(4);
        assertThat(RepeatSentenceContent.measure(sentence, "", shares).band()).isZero();
    }

    /** The rule as it was written before versions could set thresholds. */
    private static int previousBand(int inSequence, int total) {
        if (inSequence == total) {
            return 3;
        }
        if (2 * inSequence >= total) {
            return 2;
        }
        return inSequence > 0 ? 1 : 0;
    }

    private static String sentence(int words) {
        List<String> list = new ArrayList<>();
        for (int index = 0; index < words; index++) {
            list.add("word" + (char) ('a' + index % 26) + (char) ('a' + index / 26));
        }
        return String.join(" ", list);
    }

    private static EffectiveRubric rubric(Map<String, List<String>> texts, Map<String, List<Integer>> thresholds) {
        TaskRubric task = CATALOG.find(RS).orElseThrow();
        RubricParameters base = CATALOG.defaultParameters(RS);
        return new EffectiveRubric(task, new RubricParameters(base.traitWeights(), base.formBands(),
                base.gateEnabled(), TABLE, texts.isEmpty() && !thresholds.isEmpty() ? sevenLevels(thresholds) : texts,
                thresholds));
    }

    /** An Azure trait with six thresholds needs seven level texts. */
    private static Map<String, List<String>> sevenLevels(Map<String, List<Integer>> thresholds) {
        List<String> texts = new ArrayList<>();
        for (int level = 0; level <= 6; level++) {
            texts.add("Level " + level);
        }
        return Map.of(thresholds.keySet().iterator().next(), texts);
    }
}
