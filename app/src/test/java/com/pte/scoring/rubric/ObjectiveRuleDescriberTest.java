package com.pte.scoring.rubric;

import com.pte.scoring.rubric.ObjectiveRulePolicy.Credit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.OrderUnit;
import com.pte.scoring.rubric.ObjectiveRulePolicy.WordOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The words for each rule family and policy, and which policies a family allows. */
class ObjectiveRuleDescriberTest {

    private static final ObjectiveRulePolicy D = ObjectiveRulePolicy.DEFAULT;

    private static String vi(ObjectiveRuleFamily family, ObjectiveRulePolicy policy) {
        return ObjectiveRuleDescriber.describe(family, policy).vi();
    }

    @ParameterizedTest
    @EnumSource(ObjectiveRuleFamily.class)
    void everyFamilyHasADescriptionInBothLanguagesThatStatesAPercentage(ObjectiveRuleFamily family) {
        ObjectiveRuleDescriber.Text text = ObjectiveRuleDescriber.describe(family, D);
        assertThat(text.vi()).contains("100%").endsWith(".");
        assertThat(text.en()).contains("100%").endsWith(".");
    }

    @Test
    void theDefaultsReadAsTheFormulasTheScorersApply() {
        assertThat(vi(ObjectiveRuleFamily.CHOICES, D)).isEqualTo(
                "Điểm câu = (số lựa chọn đúng − số lựa chọn sai) ÷ số đáp án đúng × 100%, không thấp hơn 0%.");
        assertThat(vi(ObjectiveRuleFamily.TYPED_GAPS, D)).isEqualTo("Điểm câu = số ô điền đúng ÷ tổng số ô × 100%;"
                + " không phân biệt chữ hoa, chữ thường và khoảng trắng thừa.");
        assertThat(vi(ObjectiveRuleFamily.GAPS, D)).isEqualTo("Điểm câu = số ô điền đúng ÷ tổng số ô × 100%.");
    }

    @Test
    void eachChoiceChangesTheWords() {
        assertThat(vi(ObjectiveRuleFamily.CHOICES, new ObjectiveRulePolicy(Credit.PARTIAL, 2, D.orderUnit(), false,
                D.wordOrder()))).contains("2 × số lựa chọn sai");
        assertThat(vi(ObjectiveRuleFamily.WORD_CHOICES, new ObjectiveRulePolicy(Credit.PARTIAL, 0, D.orderUnit(),
                false, D.wordOrder()))).contains("không bị trừ");
        assertThat(vi(ObjectiveRuleFamily.CHOICES, new ObjectiveRulePolicy(Credit.ALL_OR_NOTHING, 1, D.orderUnit(),
                false, D.wordOrder()))).contains("còn lại được 0%");
        assertThat(vi(ObjectiveRuleFamily.ORDER, new ObjectiveRulePolicy(D.credit(), 1, OrderUnit.POSITIONS, false,
                D.wordOrder()))).contains("đúng vị trí");
        assertThat(vi(ObjectiveRuleFamily.DICTATION, new ObjectiveRulePolicy(D.credit(), 1, D.orderUnit(), true,
                WordOrder.ANY_ORDER))).contains("không cần đúng thứ tự").contains("phân biệt chữ hoa");
    }

    @Test
    void singleChoiceScoresAreWrittenIn() {
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, new ObjectiveRulePolicy(D.credit(), 1, D.orderUnit(), false,
                D.wordOrder(), 80, 20))).isEqualTo("Chọn đúng đáp án được 80%; chọn sai được 20%; bỏ trống được 0%.");
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, new ObjectiveRulePolicy(D.credit(), 1, D.orderUnit(), false,
                D.wordOrder(), 90, 0))).isEqualTo("Chọn đúng đáp án được 90%; chọn sai hoặc bỏ trống được 0%.");
        assertThat(vi(ObjectiveRuleFamily.SINGLE_CHOICE, D))
                .isEqualTo("Chọn đúng đáp án được 100%; chọn sai hoặc bỏ trống được 0%.");
    }

    @Test
    void singleChoiceScoresStayWithin0To100AndWrongNeverAboveRight() {
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(80, 20))).isTrue();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(50, 60))).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(101, 0))).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(scores(100, -1))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(scores(80, 0))).isFalse();
    }

    private static ObjectiveRulePolicy scores(int right, int wrong) {
        return new ObjectiveRulePolicy(D.credit(), 1, D.orderUnit(), false, D.wordOrder(), right, wrong);
    }

    @Test
    void aFamilyAllowsOnlyItsOwnChoicesAndAPenaltyInRange() {
        ObjectiveRulePolicy positions = new ObjectiveRulePolicy(D.credit(), 1, OrderUnit.POSITIONS, false,
                D.wordOrder());
        assertThat(ObjectiveRuleFamily.ORDER.allows(positions)).isTrue();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(positions)).isFalse();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(D)).isTrue();
        assertThat(ObjectiveRuleFamily.SINGLE_CHOICE.allows(new ObjectiveRulePolicy(Credit.ALL_OR_NOTHING, 1,
                D.orderUnit(), false, D.wordOrder()))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(new ObjectiveRulePolicy(Credit.PARTIAL, 5, D.orderUnit(),
                false, D.wordOrder()))).isTrue();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(new ObjectiveRulePolicy(Credit.PARTIAL, 6, D.orderUnit(),
                false, D.wordOrder()))).isFalse();
        assertThat(ObjectiveRuleFamily.CHOICES.allows(new ObjectiveRulePolicy(Credit.PARTIAL, -1, D.orderUnit(),
                false, D.wordOrder()))).isFalse();
    }
}
