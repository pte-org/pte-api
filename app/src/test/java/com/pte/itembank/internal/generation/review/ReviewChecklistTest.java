package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewChecklistTest {

    @Test
    void readsTheNameInParenthesesAndMakesOneForALineWithout() {
        PromptContent prompt = new PromptContent("Reviewer", List.of(), List.of(new PromptContent.Section("checklist",
                "Your Review Checklist", List.of(Block.list("", List.of(
                        "Task fidelity (taskFidelity): Does it fit?",
                        "Ocean topic (oceanTopic): Is it about the ocean?",
                        "Hihi"))))));

        assertThat(ReviewChecklist.keys(prompt)).containsExactly("taskFidelity", "oceanTopic", "hihi");
    }

    @Test
    void fallsBackToTheBuiltInChecksWithoutAChecklist() {
        assertThat(ReviewChecklist.keys(null)).hasSize(ReviewPromptContent.CHECKS.size());
    }

    @Test
    void theShippedReviewerPromptListsTheSixBuiltInChecks() {
        assertThat(ReviewChecklist.keys(ReviewPromptDefaults.content()))
                .containsExactlyElementsOf(ReviewPromptContent.CHECKS.stream().map(ReviewPromptContent.Check::key)
                        .toList());
    }

    @Test
    void aChecklistSectionWithNoCriterionGivesNoKeys() {
        PromptContent prompt = new PromptContent("Reviewer", List.of(), List.of(new PromptContent.Section("checklist",
                "Checklist", List.of(Block.text("", "There are no review criteria.")))));

        assertThat(ReviewChecklist.keys(prompt)).isEmpty();
    }

    @Test
    void namesEachCriterionAsTheEditorWroteIt() {
        com.pte.itembank.internal.generation.prompt.PromptContent prompt =
                new com.pte.itembank.internal.generation.prompt.PromptContent("Reviewer", java.util.List.of(),
                        java.util.List.of(new com.pte.itembank.internal.generation.prompt.PromptContent.Section(
                                "checklist", "Checklist", java.util.List.of(com.pte.itembank.PromptDocument.Block.list("",
                                        java.util.List.of("Task fidelity (taskFidelity): Is it this task?",
                                                "Ocean topic: Is it about the sea?"))))));

        org.assertj.core.api.Assertions.assertThat(ReviewChecklist.names(prompt)).containsExactly(
                java.util.Map.entry("taskFidelity", "Task fidelity"), java.util.Map.entry("oceanTopic", "Ocean topic"));
    }
}
