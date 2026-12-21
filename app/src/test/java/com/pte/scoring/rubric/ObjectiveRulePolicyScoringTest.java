package com.pte.scoring.rubric;

import com.pte.scoring.internal.service.objective.ObjectiveScoringService;
import com.pte.scoring.rubric.ObjectiveRulePolicy.Credit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.OrderUnit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.WordOrder;
import com.pte.scoring.support.SubmittedAnswerFixtures;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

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

    private static ObjectiveRulePolicy credit(Credit credit, int penalty) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(credit, penalty, d.orderUnit(), d.caseSensitive(), d.wordOrder());
    }

    private static ObjectiveRulePolicy order(OrderUnit unit) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(d.credit(), d.wrongPenalty(), unit, d.caseSensitive(), d.wordOrder());
    }

    private static ObjectiveRulePolicy text(boolean caseSensitive, WordOrder wordOrder) {
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(d.credit(), d.wrongPenalty(), d.orderUnit(), caseSensitive, wordOrder);
    }

    private int score(String type, String options, String payload, String reference, ObjectiveRulePolicy policy) {
        return service.score(SubmittedAnswerFixtures.answer(type, options, payload, reference), policy);
    }

    @Test
    void singleChoiceScoresWhatTheVersionSetsAndAMissingAnswerStaysZero() {
        String single = "[{\"text\":\"a\",\"correct\":false,\"orderIndex\":0},"
                + "{\"text\":\"b\",\"correct\":true,\"orderIndex\":1}]";
        ObjectiveRulePolicy d = ObjectiveRulePolicy.DEFAULT;
        ObjectiveRulePolicy custom = new ObjectiveRulePolicy(d.credit(), d.wrongPenalty(), d.orderUnit(),
                d.caseSensitive(), d.wordOrder(), 80, 20);
        assertThat(score("MC_READING_SINGLE", single, "1", null, custom)).isEqualTo(80);
        assertThat(score("SELECT_MISSING_WORD", single, "0", null, custom)).isEqualTo(20);
        assertThat(score("MC_LISTENING_SINGLE", single, "", null, custom)).isZero();
        assertThat(score("MC_READING_SINGLE", single, "1", null, d)).isEqualTo(100);
    }

    @Test
    void multipleChoiceWithoutPenaltyCountsOnlyTheRightChoices() {
        ObjectiveRulePolicy noPenalty = credit(Credit.PARTIAL, 0);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,2,3", null, noPenalty)).isEqualTo(50);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1,2,3", null, noPenalty)).isEqualTo(100);
    }

    @Test
    void aHeavierPenaltyStillNeverGoesBelowZero() {
        ObjectiveRulePolicy penaltyTwo = credit(Credit.PARTIAL, 2);
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,1,2", null, penaltyTwo)).isZero(); // 2 - 2 x 1
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,1", null, penaltyTwo)).isEqualTo(100);
        assertThat(score("MC_LISTENING_MULTIPLE", MULTIPLE, "0,2,3", null, penaltyTwo)).isZero();
    }

    @Test
    void allOrNothingNeedsEveryRightChoiceAndNoWrongOne() {
        ObjectiveRulePolicy all = credit(Credit.ALL_OR_NOTHING, 1);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1", null, all)).isEqualTo(100);
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0", null, all)).isZero();
        assertThat(score("MC_READING_MULTIPLE", MULTIPLE, "0,1,2", null, all)).isZero();
    }

    @Test
    void highlightIncorrectWordsFollowsTheSameChoicePolicy() {
        assertThat(score("HIGHLIGHT_INCORRECT_WORDS", null, "1,3,5", "[1,3]", credit(Credit.PARTIAL, 0)))
                .isEqualTo(100);
        assertThat(score("HIGHLIGHT_INCORRECT_WORDS", null, "1", "[1,3]", credit(Credit.ALL_OR_NOTHING, 1)))
                .isZero();
    }

    @Test
    void reOrderCanCountParagraphsInPlaceOrOnlyAWholeRightOrder() {
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,3,2", null, order(OrderUnit.POSITIONS)))
                .isEqualTo(50);
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "1,2,3,0", null, order(OrderUnit.POSITIONS))).isZero();
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,2,3", null, order(OrderUnit.ALL_OR_NOTHING)))
                .isEqualTo(100);
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,3,2", null, order(OrderUnit.ALL_OR_NOTHING)))
                .isZero();
        // The same answer under the default, adjacent pairs: 1 of 3 pairs.
        assertThat(score("RE_ORDER_PARAGRAPHS", REORDER, "0,1,3,2", null, ObjectiveRulePolicy.DEFAULT))
                .isEqualTo(33);
    }

    @Test
    void gapsCanBeScoredAllOrNothing() {
        ObjectiveRulePolicy all = credit(Credit.ALL_OR_NOTHING, 1);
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
}
