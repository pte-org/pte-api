package com.pte.scoring.rubric;

import com.pte.scoring.rubric.ObjectiveRulePolicy.Credit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.WordOrder;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** The words for each rule family and policy, and which policies a family allows. */
class ObjectiveRuleDescriberTest {

    private static final ObjectiveRulePolicy D = ObjectiveRulePolicy.DEFAULT;

    private static String vi(ObjectiveRuleFamily family, ObjectiveRulePolicy policy) {
        return ObjectiveRuleDescriber.describe(family, policy).vi();
    }

    @ParameterizedTest
    @EnumSource(ObjectiveRuleFamily.class)
    void everyFamilyHasADescriptionInBothLanguagesOnTheHundredPointScale(ObjectiveRuleFamily family) {
        ObjectiveRuleDescriber.Text text = ObjectiveRuleDescriber.describe(family, D);
        assertThat(text.vi()).contains("100").doesNotContain("%").endsWith(".");
        assertThat(text.en()).contains("100").doesNotContain("%").endsWith(".");
    }

    @Test
    void theDefaultsReadAsTheFormulasTheScorersApply() {
        assertThat(vi(ObjectiveRuleFamily.CHOICES, D)).isEqualTo(
                "Điểm câu = (100 × số lựa chọn đúng − 100 × số lựa chọn sai) ÷ số đáp án đúng, không thấp hơn 0; làm tròn nửa lên.");
        assertThat(ObjectiveRuleDescriber.describe(ObjectiveRuleFamily.WORD_CHOICES, D).en()).isEqualTo(
                "Item score = (100 × right words − 100 × wrong picks) ÷ words to find, never below 0; rounded half up.");
        assertThat(vi(ObjectiveRuleFamily.TYPED_GAPS, D)).isEqualTo("Điểm câu = 100 × số ô điền đúng ÷ tổng số ô;"
                + " không phân biệt chữ hoa, chữ thường và khoảng trắng thừa; làm tròn nửa lên.");
        assertThat(vi(ObjectiveRuleFamily.GAPS, D)).isEqualTo("Điểm câu = 100 × số ô điền đúng ÷ tổng số ô; làm tròn nửa lên.");
        assertThat(vi(ObjectiveRuleFamily.ORDER, D))
                .isEqualTo("Điểm câu = 100 × số cặp đoạn liền kề đúng thứ tự ÷ (số đoạn − 1); làm tròn nửa lên.");
        assertThat(vi(ObjectiveRuleFamily.DICTATION, D)).isEqualTo("Điểm câu = 100 × số từ của câu gốc được viết đúng"
                + " và đúng thứ tự ÷ số từ của câu gốc; không phân biệt chữ hoa, chữ thường và bỏ qua dấu câu; làm tròn nửa lên.");
    }

    @Test
    void choicePointsAreWrittenInWithTheDecimalSignOfEachLanguage() {
        ObjectiveRuleDescriber.Text text = ObjectiveRuleDescriber.describe(ObjectiveRuleFamily.CHOICES,
                choices(Credit.PARTIAL, "80", "12.50"));
        assertThat(text.vi()).isEqualTo(
                "Điểm câu = (80 × số lựa chọn đúng − 12,5 × số lựa chọn sai) ÷ số đáp án đúng, không thấp hơn 0; làm tròn nửa lên.");
        assertThat(text.en()).isEqualTo(
                "Item score = (80 × right choices − 12.5 × wrong choices) ÷ right answers, never below 0; rounded half up.");
    }

    @Test
    void eachChoiceChangesTheWords() {
        assertThat(vi(ObjectiveRuleFamily.WORD_CHOICES, choices(Credit.PARTIAL, "100", "0")))
                .isEqualTo("Điểm câu = 100 × số từ chọn đúng ÷ số từ sai cần tìm; chọn nhầm không bị trừ; làm tròn nửa lên.");
        assertThat(vi(ObjectiveRuleFamily.CHOICES, choices(Credit.ALL_OR_NOTHING, "100", "100")))
                .contains("còn lại được 0 điểm");
        assertThat(vi(ObjectiveRuleFamily.DICTATION, new ObjectiveRulePolicy(D.credit(), D.rightPoints(),
                D.wrongPoints(), true, WordOrder.ANY_ORDER)))
                .contains("không cần đúng thứ tự").contains("phân biệt chữ hoa");
    }

    @Test
    void thePointsOfARightUnitAreWrittenIntoOrderGapsAndDictation() {
        ObjectiveRulePolicy points = choices(Credit.PARTIAL, "80.5", "100");
        assertThat(vi(ObjectiveRuleFamily.ORDER, points))
                .isEqualTo("Điểm câu = 80,5 × số cặp đoạn liền kề đúng thứ tự ÷ (số đoạn − 1); làm tròn nửa lên.");
        assertThat(ObjectiveRuleDescriber.describe(ObjectiveRuleFamily.ORDER, points).en())
                .isEqualTo("Item score = 80.5 × adjacent pairs in the right order ÷ (paragraphs − 1); rounded half up.");
        assertThat(vi(ObjectiveRuleFamily.GAPS, points)).isEqualTo("Điểm câu = 80,5 × số ô điền đúng ÷ tổng số ô; làm tròn nửa lên.");
        assertThat(vi(ObjectiveRuleFamily.TYPED_GAPS, points)).startsWith("Điểm câu = 80,5 × số ô điền đúng");
        assertThat(vi(ObjectiveRuleFamily.DICTATION, points)).startsWith(
                "Điểm câu = 80,5 × số từ của câu gốc được viết đúng và đúng thứ tự ÷ số từ của câu gốc");
        assertThat(vi(ObjectiveRuleFamily.GAPS, choices(Credit.ALL_OR_NOTHING, "80", "100")))
                .contains("100 điểm").doesNotContain("80");
    }

    @Test
    void theRoundingIsWrittenOnlyWhereAPartlyRightAnswerRounds() {
        ObjectiveRulePolicy down = new ObjectiveRulePolicy(D.credit(), D.rightPoints(), D.wrongPoints(), false,
                D.wordOrder(), D.rightScore(), D.wrongScore(), ScoreRounding.HALF_DOWN);
        assertThat(vi(ObjectiveRuleFamily.GAPS, down)).isEqualTo("Điểm câu = 100 × số ô điền đúng ÷ tổng số ô;"
                + " làm tròn nửa xuống.");
        assertThat(ObjectiveRuleDescriber.describe(ObjectiveRuleFamily.ORDER, down).en())
                .isEqualTo("Item score = 100 × adjacent pairs in the right order ÷ (paragraphs − 1); rounded half down.");
        assertThat(vi(ObjectiveRuleFamily.CHOICES, choices(Credit.ALL_OR_NOTHING, "100", "100")))
                .doesNotContain("làm tròn");
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, D)).doesNotContain("làm tròn");
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(down)).isFalse();
        assertThat(ObjectiveRuleFamily.DICTATION.allows(down)).isTrue();
    }

    @Test
    void singleChoiceScoresAreWrittenIn() {
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, scores(80, 20)))
                .isEqualTo("Chọn đúng đáp án được 80 điểm; chọn sai được 20 điểm; bỏ trống được 0 điểm.");
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, scores(90, 0)))
                .isEqualTo("Chọn đúng đáp án được 90 điểm; chọn sai hoặc bỏ trống được 0 điểm.");
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, D))
                .isEqualTo("Chọn đúng đáp án được 100 điểm; chọn sai hoặc bỏ trống được 0 điểm.");
    }

    @Test
    void singleChoiceScoresStayWithin0To100AndWrongNeverAboveRight() {
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(80, 20))).isTrue();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(50, 60))).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(101, 0))).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(100, -1))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(scores(80, 0))).isFalse();
    }

    @Test
    void choicePointsAreNotNegativeHaveAtMostTwoDecimalsAndARightChoiceAtMost100() {
        assertThat(ObjectiveRuleFamily.CHOICES.allows(choices(Credit.PARTIAL, "100", "250.75"))).isTrue();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(choices(Credit.PARTIAL, "33.33", "0"))).isTrue();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(choices(Credit.PARTIAL, "100.01", "100"))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(choices(Credit.PARTIAL, "100", "-1"))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(choices(Credit.PARTIAL, "33.333", "100"))).isFalse();
        assertThat(ObjectiveRuleFamily.WORD_CHOICES.allows(choices(Credit.PARTIAL, "100.0", "100.00"))).isTrue();
    }

    @Test
    void aFamilyAllowsOnlyItsOwnChoices() {
        ObjectiveRulePolicy anyOrder = new ObjectiveRulePolicy(D.credit(), D.rightPoints(), D.wrongPoints(),
                false, WordOrder.ANY_ORDER);
        assertThat(ObjectiveRuleFamily.DICTATION.allows(anyOrder)).isTrue();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(anyOrder)).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(D)).isTrue();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(choices(Credit.ALL_OR_NOTHING, "100", "100"))).isFalse();
        assertThat(ObjectiveRuleFamily.ORDER.allows(choices(Credit.PARTIAL, "100", "50"))).isFalse();
    }

    @Test
    void orderGapsAndDictationTakeOnlyThePointsOfARightUnit() {
        ObjectiveRulePolicy eighty = choices(Credit.PARTIAL, "80", "100");
        for (ObjectiveRuleFamily family : new ObjectiveRuleFamily[] {ObjectiveRuleFamily.ORDER, ObjectiveRuleFamily.GAPS,
                ObjectiveRuleFamily.TYPED_GAPS, ObjectiveRuleFamily.DICTATION}) {
            assertThat(family.allows(eighty)).as(family.name()).isTrue();
            assertThat(family.allows(choices(Credit.PARTIAL, "100.01", "100"))).as(family.name()).isFalse();
            assertThat(family.allows(choices(Credit.PARTIAL, "80", "0"))).as(family.name()).isFalse();
        }
        assertThat(ObjectiveRuleFamily.ORDER.allows(choices(Credit.ALL_OR_NOTHING, "100", "100"))).isFalse();
        assertThat(ObjectiveRuleFamily.DICTATION.allows(choices(Credit.ALL_OR_NOTHING, "100", "100"))).isFalse();
        assertThat(ObjectiveRuleFamily.GAPS.allows(choices(Credit.ALL_OR_NOTHING, "100", "100"))).isTrue();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(eighty)).isFalse();
    }

    private static ObjectiveRulePolicy choices(Credit credit, String rightPoints, String wrongPoints) {
        return new ObjectiveRulePolicy(credit, new BigDecimal(rightPoints), new BigDecimal(wrongPoints), false,
                D.wordOrder());
    }

    private static ObjectiveRulePolicy scores(int right, int wrong) {
        return new ObjectiveRulePolicy(D.credit(), D.rightPoints(), D.wrongPoints(), false, D.wordOrder(), right,
                wrong);
    }
}
