package com.pte.scoring.internal.rubric.speech;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.catalog.RubricCatalogImpl;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.RubricScorer;
import com.pte.scoring.rubric.RubricTraits;
import com.pte.scoring.rubric.TraitScoreSet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End to end from Azure's raw numbers to the item score: the same recording scores lower under a version whose
 * "Azure score >=" thresholds are stricter, with no change to weights, texts or the Azure call.
 */
class ThresholdChangesItemScoreTest {

    private static final RubricCatalog CATALOG = new RubricCatalogImpl();
    private static final String RS = "REPEAT_SENTENCE";
    private static final String TABLE = String.valueOf(RubricConstants.AZURE_BAND_MAPPING_VERSION_1);
    private static final double ACCURACY = 82.0;
    private static final double FLUENCY = 82.0;
    private static final double PROSODY = 82.0;
    private static final int CONTENT = 3;

    @Test
    void stricterAzureThresholdsLowerTheSameRecordingsItemScore() {
        EffectiveRubric pearson = rubric(Map.of());
        EffectiveRubric strict = rubric(Map.of(
                RubricTraits.PRONUNCIATION, List.of(50, 65, 80, 90, 98),
                RubricTraits.ORAL_FLUENCY, List.of(50, 65, 80, 90, 98)));

        SpeechBands before = SpeechBands.of(SpeechBands.mappingOf(pearson), ACCURACY, FLUENCY, PROSODY);
        SpeechBands after = SpeechBands.of(SpeechBands.mappingOf(strict), ACCURACY, FLUENCY, PROSODY);
        int scoreBefore = RubricScorer.score(pearson, new TraitScoreSet(before.traitsWithContent(CONTENT), null))
                .itemScore();
        int scoreAfter = RubricScorer.score(strict, new TraitScoreSet(after.traitsWithContent(CONTENT), null))
                .itemScore();

        assertThat(after.pronunciation()).isLessThan(before.pronunciation());
        assertThat(after.oralFluency()).isLessThan(before.oralFluency());
        assertThat(scoreAfter).isLessThan(scoreBefore);
    }

    private static EffectiveRubric rubric(Map<String, List<Integer>> thresholds) {
        RubricParameters base = CATALOG.defaultParameters(RS);
        return new EffectiveRubric(CATALOG.find(RS).orElseThrow(), new RubricParameters(base.traitWeights(),
                base.formBands(), base.gateEnabled(), TABLE, Map.of(), thresholds));
    }
}
