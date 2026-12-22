package com.pte.scoring.rubric;

import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.rubric.ObjectiveRulePolicy.Credit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.WordOrder;
import com.pte.scoring.support.SubmittedAnswerFixtures;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each policy option a rubric version may choose, scored by the real objective scorers. The defaults are covered by
 * {@link ObjectiveRuleConsistencyTest} and the scorer tests, which all run with {@link ObjectiveRulePolicy#DEFAULT}.
 */
class ObjectiveRulePolicyScoringTest {

    private final ObjectiveScoringService service = new ObjectiveScoringService(JsonMapper.builder().build());

    private static final String MULTIPLE = "[{\"text\":\"a\",\"correct\":true,\"orderIndex\":0},"
            + "{\"text\":\"b\",\"correct\":true,\"orderIndex\":1},"
            + "{\"text\":\"c\",\"correct\":false,\"orderIndex\":2},"
            + "{\"text\":\"d\",\"correct\":false,\"orderIndex\":3}]";
    private static final String REORDER = "[{\"text\":\"p0\",\"correct\":false,\"orderIndex\":0},"
            + "{\"text\":\"p1\",\"correct\":false,\"orderIndex\":1},"
            + "{\"text\":\"p2\",\"correct\":false,\"orderIndex\":2},"
            + "{\"text\":\"p3\",\"correct\":false,\"orderIndex\":3}]";
    private static final String DRAG_AND_DROP = "[{\"text\":\"x\",\"correct\":true,\"orderIndex\":0,\"correctGapIndex\":0},"
            + "{\"text\":\"y\",\"correct\":false,\"orderIndex\":1},"
            + "{\"text\":\"z\",\"correct\":true,\"orderIndex\":4,\"correctGapIndex\":1},"
            + "{\"text\":\"w\",\"correct\":true,\"orderIndex\":6,\"correctGapIndex\":2}]";

    private static ObjectiveRulePolicy credit(Credit credit, String rightPoints, String wrongPoints) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(credit, new BigDecimal(rightPoints), new BigDecimal(wrongPoints),
                d.caseSensitive(), d.wordOrder());
    }

    private static ObjectiveRulePolicy points(String rightPoints) {
        return credit(Credit.PARTIAL, rightPoints, "100");
    }

    private static ObjectiveRulePolicy dictation(String rightPoints, WordOrder wordOrder) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(d.credit(), new BigDecimal(rightPoints), d.wrongPoints(), d.caseSensitive(),
                wordOrder);
    }

    private static ObjectiveRulePolicy text(boolean caseSensitive, WordOrder wordOrder) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(d.credit(), d.rightPoints(), d.wrongPoints(), caseSensitive, wordOrder);
    }

    private int score(String type, String options, String payload, String reference, ObjectiveRulePolicy policy) {
        return service.score(SubmittedAnswerFixtures.answer(type, options, payload, reference), policy);
    }

    @Test
    void singleChoiceScoresWhatTheVersionSetsAndAMissingAnswerStaysZero() {
        String single = "[{\"text\":\"a\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"b\",\"correct\":true,\"orderIndex\":1}]";
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        ObjectiveRulePolicy custom = new ObjectiveRulePolicy(d.credit(), d.rightPoints(), d.wrongPoints(),
                d.caseSensitive(), d.wordOrder(), 80, 20);
        assertThat(score("MC_READING_SINGLE", single, "1", null, custom)).isEqualTo(80);
        assertThat(score("SELECT_MISSING_WORD", single, "0", null, custom)).isEqualTo(20);
        assertThat(score("MC_LISTENING_SINGLE", single, "", null, custom)).isZero();
        assertThat(score("MC_READING_SINGLE", single, "1", null, d)).isEqualTo(100);
    }

    @Test
    void multipleChoiceWithoutPenaltyCountsOnlyTheRightChoices() {
        ObjectiveRulePolicy noPenalty = credit(Credit.PARTIAL, "100", "0");
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,2,3", null, noPenalty)).isEqualTo(50);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1,2,3", null, noPenalty)).isEqualTo(100);
    }

    @Test
    void aHeavierPenaltyStillNeverGoesBelowZero() {
        ObjectiveRulePolicy penaltyTwo = credit(Credit.PARTIAL, "100", "200");
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,1,2", null, penaltyTwo)).isZero(); // 2 - 2 x 1
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,1", null, penaltyTwo)).isEqualTo(100);
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,2,3", null, penaltyTwo)).isZero();
    }

    @Test
    void allOrNothingNeedsEveryRightChoiceAndNoWrongOne() {
        ObjectiveRulePolicy all = credit(Credit.ALL_OR_NOTHING, "80", "0");
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1", null, all)).isEqualTo(100);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0", null, all)).isZero();
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1,2", null, all)).isZero();
    }

    @Test
    void theDefaultPointsScoreExactlyAsTheOldPenaltyOfOneRightChoice() {
        for (int total = 1; total <= 6; total++) {
            for (int right = 0; right <= total; right++) {
                for (int wrong = 0; wrong <= 4; wrong++) {
                    int old = Math.round((float) 100 * Math.max(right - wrong, 0) / total);
                    assertThat(ObjectiveRulePolicy.DEFAULT.choices(right, wrong, total)).isEqualTo(old);
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            // right points, wrong points, right chosen, wrong chosen, right answers, item score
            "80, 50, 2, 1, 3, 37",     // (160 - 50) / 3 = 36.67
            "100, 50, 2, 1, 3, 50",    // (200 - 50) / 3
            "100, 0, 2, 3, 3, 67",     // a wrong choice costs nothing
            "12.5, 0, 1, 0, 1, 13",    // 12.5 rounds half up
            "100, 150, 1, 1, 2, 0",    // below 0 stays 0
            "33.33, 0, 3, 0, 3, 33",
    })
    void partialCreditSharesTheEarnedPointsOverTheRightAnswers(String rightPoints, String wrongPoints, int right,
            int wrong, int total, int expected) {
        assertThat(credit(Credit.PARTIAL, rightPoints, wrongPoints).choices(right, wrong, total)).isEqualTo(expected);
    }

    @Test
    void allOrNothingIgnoresThePointsOfAChoice() {
        ObjectiveRulePolicy all = credit(Credit.ALL_OR_NOTHING, "40", "10");
        assertThat(all.choices(3, 0, 3)).isEqualTo(100);
        assertThat(all.choices(2, 0, 3)).isZero();
        assertThat(all.choices(0, 0, 0)).isZero();
    }

    @Test
    void highlightIncorrectWordsFollowsTheSameChoicePolicy() {
        assertThat(score("HIGHLIGHT_INCORRECT_WORDS", null, "1,3,5", "[1,3]", credit(Credit.PARTIAL, "100", "0")))
                .isEqualTo(100);
        assertThat(score("HIGHLIGHT_INCORRECT_WORDS", null, "1", "[1,3]", credit(Credit.ALL_OR_NOTHING, "100", "100")))
                .isZero();
    }

    @Test
    void theDefaultPointsShareExactlyAsTheOldHundredPointShare() {
        for (int total = 1; total <= 12; total++) {
            for (int earned = 0; earned <= total; earned++) {
                int old = Math.round((float) 100 * earned / total);
                assertThat(ObjectiveRulePolicy.DEFAULT.partial(earned, total)).isEqualTo(old);
            }
        }
        assertThat(ObjectiveRulePolicy.DEFAULT.partial(0, 0)).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            // right points, right units, units, item score
            "80, 1, 3, 27",     // 26.67
            "80, 3, 4, 60",
            "12.5, 1, 1, 13",   // 12.5 rounds half up
            "50, 1, 4, 13",     // 12.5 rounds half up
            "33.33, 3, 3, 33",
            "80, 0, 3, 0",
    })
    void partialCreditSharesTheRightPointsOverTheUnits(String rightPoints, int earned, int total, int expected) {
        assertThat(points(rightPoints).partial(earned, total)).isEqualTo(expected);
    }

    @Test
    void halfDownRoundsAnExactHalfDownAndLeavesEveryOtherScoreAsHalfUp() {
        ObjectiveRulePolicy up = points("50");
        ObjectiveRulePolicy down = rounding(up, ScoreRounding.HALF_DOWN);
        assertThat(up.partial(1, 4)).isEqualTo(13);   // 12.5
        assertThat(down.partial(1, 4)).isEqualTo(12);
        assertThat(down.partial(1, 3)).isEqualTo(17);  // 16.67 is not a half
        assertThat(down.partial(1, 6)).isEqualTo(8);   // 8.33
        ObjectiveRulePolicy choices = rounding(credit(Credit.PARTIAL, "25", "0"), ScoreRounding.HALF_DOWN);
        assertThat(choices.choices(1, 0, 2)).isEqualTo(12); // 12.5
        assertThat(credit(Credit.PARTIAL, "25", "0").choices(1, 0, 2)).isEqualTo(13);
        // The same answer under every task type that rounds: 5 paragraphs, 1 pair of 4 right.
        assertThat(score("RE_ORDER_PARAGRAPHS", "[{\"text\":\"a\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"b\",\"correct\":false,\"orderIndex\":1},"
                + "{\"text\":\"c\",\"correct\":false,\"orderIndex\":2},"
                + "{\"text\":\"d\",\"correct\":false,\"orderIndex\":3},"
                + "{\"text\":\"e\",\"correct\":false,\"orderIndex\":4}]", "0,1,3,2,4", null, down)).isEqualTo(12);
    }

    @Test
    void allOrNothingNeverRounds() {
        ObjectiveRulePolicy all = rounding(credit(Credit.ALL_OR_NOTHING, "100", "100"), ScoreRounding.HALF_DOWN);
        assertThat(all.partial(4, 4)).isEqualTo(100);
        assertThat(all.choices(2, 0, 2)).isEqualTo(100);
        assertThat(all.partial(3, 4)).isZero();
    }

    private static ObjectiveRulePolicy rounding(ObjectiveRulePolicy p, ScoreRounding rounding) {
        return new ObjectiveRulePolicy(p.credit(), p.rightPoints(), p.wrongPoints(), p.caseSensitive(), p.wordOrder(),
                p.rightScore(), p.wrongScore(), rounding);
    }

    @Test
    void reOrderGivesEachRightAdjacentPairItsPoints() {
        // 1 of 3 pairs right.
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,3,2", null, ObjectiveRulePolicy.DEFAULT))
                .isEqualTo(33);
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,3,2", null, points("80"))).isEqualTo(27);
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,2,3", null, points("80"))).isEqualTo(80);
        String one = "[{\"text\":\"p0\",\"correct\":false,\"orderIndex\":0}]";
        assertThat(score("RE_ORDER_PARAGRAPHS", one, "0", null, points("80"))).isEqualTo(80);
    }

    @Test
    void gapsGiveEachRightGapItsPointsUnlessAllOrNothing() {
        assertThat(score("FILL_IN_THE_BLANKS_DRAG_AND_DROP", DRAG_AND_DROP, "0,4,1", null, points("80")))
                .isEqualTo(53); // 80 x 2 / 3
        assertThat(score("FILL_IN_THE_BLANKS_DRAG_AND_DROP", DRAG_AND_DROP, "0,4,6", null, points("80")))
                .isEqualTo(80);
        assertThat(score("FILL_IN_THE_BLANKS_TYPE_IN", null, "cat,bird", "[\"cat\",\"dog\"]", points("80")))
                .isEqualTo(40);
        assertThat(credit(Credit.ALL_OR_NOTHING, "80", "100").partial(3, 3)).isEqualTo(100);
    }

    @Test
    void gapsCanBeScoredAllOrNothing() {
        ObjectiveRulePolicy all = credit(Credit.ALL_OR_NOTHING, "100", "100");
        assertThat(score("FILL_IN_THE_BLANKS_DRAG_AND_DROP", DRAG_AND_DROP, "0,4,6", null, all)).isEqualTo(100);
        assertThat(score("FILL_IN_THE_BLANKS_DRAG_AND_DROP", DRAG_AND_DROP, "0,4,1", null, all)).isZero();
        assertThat(score("FILL_IN_THE_BLANKS_TYPE_IN", null, "cat,bird", "[\"cat\",\"dog\"]", all)).isZero();
    }

    @Test
    void typedGapsCanMatchCase() {
        String reference = "[\"London\"]";
        assertThat(score("FILL_IN_THE_BLANKS_TYPE_IN", null, "london", reference, ObjectiveRulePolicy.DEFAULT))
                .isEqualTo(100);
        assertThat(score("FILL_IN_THE_BLANKS_TYPE_IN", null, "london", reference, text(true, WordOrder.IN_ORDER)))
                .isZero();
        assertThat(score("FILL_IN_THE_BLANKS_TYPE_IN", null, " London ", reference, text(true, WordOrder.IN_ORDER)))
                .isEqualTo(100);
    }

    @Test
    void dictationCanIgnoreWordOrderAndCanMatchCase() {
        String reference = "The quick brown fox";
        assertThat(score("WRITE_FROM_DICTATION", null, "the brown quick fox", reference,
                text(false, WordOrder.ANY_ORDER))).isEqualTo(100);
        // A word written twice still matches one reference word only.
        assertThat(score("WRITE_FROM_DICTATION", null, "fox fox fox fox", reference,
                text(false, WordOrder.ANY_ORDER))).isEqualTo(25);
        assertThat(score("WRITE_FROM_DICTATION", null, "the quick brown fox", reference,
                text(true, WordOrder.IN_ORDER))).isEqualTo(75);
    }

    @Test
    void dictationGivesEachRightWordItsPointsInEitherWordOrder() {
        String reference = "The quick brown fox";
        assertThat(score("WRITE_FROM_DICTATION", null, "the brown quick fox", reference,
                dictation("80", WordOrder.IN_ORDER))).isEqualTo(60); // 3 of 4 in order
        assertThat(score("WRITE_FROM_DICTATION", null, "the brown quick fox", reference,
                dictation("80", WordOrder.ANY_ORDER))).isEqualTo(80);
        assertThat(score("WRITE_FROM_DICTATION", null, "the fox", reference,
                dictation("12.5", WordOrder.ANY_ORDER))).isEqualTo(6); // 6.25
    }
}
