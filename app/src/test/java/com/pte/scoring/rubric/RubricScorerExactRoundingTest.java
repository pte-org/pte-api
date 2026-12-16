package com.pte.scoring.rubric;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.pte.scoring.rubric.RubricTestSupport.effective;
import static com.pte.scoring.rubric.RubricTestSupport.scores;
import static com.pte.scoring.rubric.RubricTestSupport.set;
import static org.assertj.core.api.Assertions.assertThat;

/** Item scores landing exactly on x.5 must round up; the expected value is computed independently in integers. */
class RubricScorerExactRoundingTest {

    /** HALF_UP of 100 × achieved / maximum: floor((200 × achieved + maximum) / (2 × maximum)). */
    private static int exactHalfUp(int achieved, int maximum) {
        return (200 * achieved + maximum) / (2 * maximum);
    }

    @Test
    void readAloudOf30Words_landingExactlyOn62Point5_roundsUpTo63() {
        // (15 + 5 + 5) / (30 + 5 + 5) * 100 = 62.5 exactly.
        ScoreTrace trace = RubricScorer.score(effective("READ_ALOUD"), new TraitScoreSet(scores(
                RubricTraits.CONTENT, 15, RubricTraits.PRONUNCIATION, 5, RubricTraits.ORAL_FLUENCY, 5), 30));

        assertThat(trace.rawPercent()).isEqualByComparingTo("62.5");
        assertThat(trace.itemScore()).isEqualTo(63);
        assertThat(trace.gateTriggeredBy()).isNull();
    }

    @Test
    void describeImageLandingOn12Point5_roundsUp() {
        ScoreTrace trace = RubricScorer.score(effective("DESCRIBE_IMAGE"), set(scores(RubricTraits.CONTENT, 2,
                RubricTraits.PRONUNCIATION, 0, RubricTraits.ORAL_FLUENCY, 0)));

        assertThat(trace.rawPercent()).isEqualByComparingTo("12.5"); // 2 / 16
        assertThat(trace.itemScore()).isEqualTo(13);
    }

    @Test
    void everyDescribeImageScore_matchesTheIndependentExactValue() {
        for (int content = 1; content <= 6; content++) { // 0 would trigger the Content gate
            for (int pron = 0; pron <= 5; pron++) {
                for (int fluency = 0; fluency <= 5; fluency++) {
                    ScoreTrace trace = RubricScorer.score(effective("DESCRIBE_IMAGE"), set(scores(
                            RubricTraits.CONTENT, content, RubricTraits.PRONUNCIATION, pron,
                            RubricTraits.ORAL_FLUENCY, fluency)));

                    assertThat(trace.itemScore()).isEqualTo(exactHalfUp(content + pron + fluency, 16));
                }
            }
        }
    }

    @Test
    void everyReadAloudScoreOf30Words_matchesTheIndependentExactValue() {
        for (int content = 0; content <= 30; content++) {
            for (int pron = 0; pron <= 5; pron++) {
                for (int fluency = 0; fluency <= 5; fluency++) {
                    ScoreTrace trace = RubricScorer.score(effective("READ_ALOUD"), new TraitScoreSet(
                            scores(RubricTraits.CONTENT, content, RubricTraits.PRONUNCIATION, pron,
                                    RubricTraits.ORAL_FLUENCY, fluency), 30));

                    assertThat(trace.itemScore()).isEqualTo(exactHalfUp(content + pron + fluency, 40));
                    assertThat(trace.rawPercent()).isEqualByComparingTo(
                            BigDecimal.valueOf(content + pron + fluency).multiply(BigDecimal.valueOf(100))
                                    .divide(BigDecimal.valueOf(40)));
                }
            }
        }
    }
}
