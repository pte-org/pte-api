package com.pte.itembank.internal.generation.review;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewFailureTest {

    @Test
    void namesEachFailedCriterionWithTheReviewersNote() {
        Map<String, ReviewVerdict.CheckResult> checks = new LinkedHashMap<>();
        checks.put("taskFidelity", new ReviewVerdict.CheckResult(true, "A Describe Image task."));
        checks.put("note-1", new ReviewVerdict.CheckResult(false, "The draft is not about birds."));
        checks.put("note-2", new ReviewVerdict.CheckResult(false, "The draft is about birds."));
        checks.put("req-1", new ReviewVerdict.CheckResult(false, "Too many stages."));
        checks.put("haha", new ReviewVerdict.CheckResult(true, "Not a criterion.", null, false));
        ReviewVerdict verdict = new ReviewVerdict("FAIL", checks, "Resolve the notes.",
                Map.of("note-1", "Lưu ý chủ đề: phải về Chim", "note-2", "Note: không về Chim"), false);

        assertThat(ReviewFailure.note(verdict, Map.of("taskFidelity", "Task fidelity")))
                .isEqualTo("Lưu ý chủ đề: phải về Chim: The draft is not about birds.\n"
                        + "Note: không về Chim: The draft is about birds.");
    }

    @Test
    void aChecklistCriterionIsNamedAsTheEditorWroteIt() {
        ReviewVerdict verdict = new ReviewVerdict("FAIL", Map.of(
                "oceanTopic", new ReviewVerdict.CheckResult(false, "No sea life.")), "Add the sea.");

        assertThat(ReviewFailure.note(verdict, Map.of("oceanTopic", "Ocean topic"))).isEqualTo("Ocean topic: No sea life.");
    }

    @Test
    void theFixStandsInWhenOnlyAWriterRequirementFailed() {
        ReviewVerdict verdict = new ReviewVerdict("FAIL", Map.of(
                "req-2", new ReviewVerdict.CheckResult(false, "Labels too long.")), " Shorten the labels. ");

        assertThat(ReviewFailure.note(verdict, Map.of())).isEqualTo("Shorten the labels.");
    }
}
