package com.pte.itembank.internal.service;

import com.pte.itembank.domain.Question;
import com.pte.itembank.domain.QuestionOption;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.internal.exception.QuestionValidationException;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Phase 02 (P2, RF-08): a hand-written question gets the same option / blank count rules the AI draft validators
 * (ChoiceValidator, BlankFillValidator) already enforce: MC single 4-5 options with exactly 1 correct, MC multiple
 * 5-7 options with 2-3 correct, dropdown 4-6 blanks each holding 1 answer + at least 3 distractors, drag-drop 3-5 gaps.
 */
class QuestionValidationAuthoringCountRulesTest {

    private final QuestionValidationHelper helper = new QuestionValidationHelper(null);

    @Test
    void mcSingle_withTwoOptions_isRejected() {
        assertThatThrownBy(() -> helper.validate(choice(PteTaskType.MC_READING_SINGLE, 2, Set.of(0))))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void mcSingle_withSixOptions_isRejected() {
        assertThatThrownBy(() -> helper.validate(choice(PteTaskType.MC_READING_SINGLE, 6, Set.of(0))))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void mcSingle_withFourOptionsAndOneCorrect_isAccepted() {
        assertThatCode(() -> helper.validate(choice(PteTaskType.MC_READING_SINGLE, 4, Set.of(1))))
                .doesNotThrowAnyException();
    }

    @Test
    void mcListeningSingle_withTwoOptions_isRejected() {
        Question question = choice(PteTaskType.MC_LISTENING_SINGLE, 2, Set.of(0));
        question.setAudioPromptRef(java.util.UUID.randomUUID());

        assertThatThrownBy(() -> helper.validate(question)).isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void mcMultiple_withOnlyOneCorrectOption_isRejected() {
        assertThatThrownBy(() -> helper.validate(choice(PteTaskType.MC_READING_MULTIPLE, 5, Set.of(0))))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void mcMultiple_withFourOptions_isRejected() {
        assertThatThrownBy(() -> helper.validate(choice(PteTaskType.MC_READING_MULTIPLE, 4, Set.of(0, 1))))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void mcMultiple_withFiveOptionsAndTwoCorrect_isAccepted() {
        assertThatCode(() -> helper.validate(choice(PteTaskType.MC_READING_MULTIPLE, 5, Set.of(0, 1))))
                .doesNotThrowAnyException();
    }

    @Test
    void dropdown_withOnlyTwoBlanks_isRejected() {
        assertThatThrownBy(() -> helper.validate(dropdown(2, 4)))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void dropdown_whenABlankHasTooFewDistractors_isRejected() {
        Question question = dropdown(4, 4);
        // Drop two distractors of the last blank so it keeps 1 answer + 1 distractor.
        question.getOptions().removeIf(option -> option.getBlankIndex() == 3 && !option.isCorrect()
                && option.getOrderIndex() % 4 >= 2);

        assertThatThrownBy(() -> helper.validate(question)).isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void dropdown_withFourBlanksOfOneAnswerAndThreeDistractors_isAccepted() {
        assertThatCode(() -> helper.validate(dropdown(4, 4))).doesNotThrowAnyException();
    }

    @Test
    void dragDrop_withOnlyTwoGaps_isRejected() {
        assertThatThrownBy(() -> helper.validate(dragDrop(2, 2)))
                .isInstanceOf(QuestionValidationException.class);
    }

    @Test
    void dragDrop_withThreeGapsAndTwoExtraWords_isAccepted() {
        assertThatCode(() -> helper.validate(dragDrop(3, 2))).doesNotThrowAnyException();
    }

    private static Question choice(PteTaskType type, int optionCount, Set<Integer> correct) {
        Question question = new Question();
        question.setPteTaskType(type);
        question.setPromptText("Passage text");
        for (int index = 0; index < optionCount; index++) {
            question.addOption(option("Option " + index, index, correct.contains(index), null, null));
        }
        return question;
    }

    /** {@code optionsPerBlank} options per blank: the first is the answer, the rest are distractors. */
    private static Question dropdown(int blanks, int optionsPerBlank) {
        Question question = new Question();
        question.setPteTaskType(PteTaskType.FILL_IN_THE_BLANKS_DROPDOWN);
        question.setPromptText("Passage with blanks");
        int order = 0;
        for (int blank = 0; blank < blanks; blank++) {
            for (int slot = 0; slot < optionsPerBlank; slot++) {
                question.addOption(option("Word " + blank + "-" + slot, order++, slot == 0, blank, null));
            }
        }
        return question;
    }

    /** One correct word per gap plus {@code extraWords} distractors in the shared word bank. */
    private static Question dragDrop(int gaps, int extraWords) {
        Question question = new Question();
        question.setPteTaskType(PteTaskType.FILL_IN_THE_BLANKS_DRAG_AND_DROP);
        question.setPromptText("Passage with gaps");
        int order = 0;
        for (int gap = 0; gap < gaps; gap++) {
            question.addOption(option("Answer " + gap, order++, true, null, gap));
        }
        for (int extra = 0; extra < extraWords; extra++) {
            question.addOption(option("Extra " + extra, order++, false, null, null));
        }
        return question;
    }

    private static QuestionOption option(String text, int order, boolean correct, Integer blankIndex,
            Integer correctGapIndex) {
        QuestionOption option = new QuestionOption();
        option.setText(text);
        option.setOrderIndex(order);
        option.setCorrect(correct);
        option.setBlankIndex(blankIndex);
        option.setCorrectGapIndex(correctGapIndex);
        return option;
    }
}
