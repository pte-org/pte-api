package com.pte.itembank.internal.generation.review;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewFeedbackTest {

    private static ReviewVerdict refused(Map<String, ReviewVerdict.CheckResult> checks, String fix,
                                         Map<String, String> requirements) {
        return new ReviewVerdict("FAIL", checks, fix, requirements, false);
    }

    @Test
    void tellsTheWriterEveryFailedCheckWithItsRuleAndNoteThenTheFix() {
        Map<String, ReviewVerdict.CheckResult> checks = new LinkedHashMap<>();
        checks.put("taskFidelity", new ReviewVerdict.CheckResult(false, "Not about the required topics."));
        checks.put("clarity", new ReviewVerdict.CheckResult(true, "Clear."));
        checks.put("note-1", new ReviewVerdict.CheckResult(false, "The scene has no birds."));

        String feedback = ReviewFeedback.of(refused(checks, "Draw birds over a starry sky.",
                Map.of("note-1", "Lưu ý chủ đề: Mọi câu hỏi phải về chủ đề Chim.")));

        assertThat(feedback)
                .startsWith(ReviewFeedback.FAILED_HEADING)
                .contains("- taskFidelity (Does this question measure the intended construct for this task type?): "
                        + "Not about the required topics.")
                .contains("- Lưu ý chủ đề: Mọi câu hỏi phải về chủ đề Chim.: The scene has no birds.")
                .contains(ReviewFeedback.FIX_HEADING + "\nDraw birds over a starry sky.")
                .endsWith(ReviewFeedback.RECONCILE)
                .doesNotContain("clarity");
    }

    @Test
    void aCheckThatCouldNotBeJudgedIsNotSentBack() {
        Map<String, ReviewVerdict.CheckResult> checks = Map.of(
                "haha", new ReviewVerdict.CheckResult(true, "Not a criterion.", null, false));

        assertThat(ReviewFeedback.of(refused(checks, "Fix it.", Map.of()))).isEqualTo("Fix it.");
    }

    @Test
    void withoutAFailedCheckTheFixIsAllThereIs() {
        assertThat(ReviewFeedback.of(refused(Map.of(), " Make the labels shorter. ", Map.of())))
                .isEqualTo("Make the labels shorter.");
        assertThat(ReviewFeedback.of(refused(null, null, Map.of()))).isEmpty();
    }
}
