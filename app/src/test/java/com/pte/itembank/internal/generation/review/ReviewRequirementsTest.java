package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewRequirementsTest {

    private static PromptContent taskPrompt(Block... blocks) {
        return new PromptContent("Answer Short Question", List.of(), List.of(
                new PromptContent.Section("requirements", "Requirements", List.of(blocks)),
                new PromptContent.Section("task-structure", "Task structure",
                        List.of(Block.list("", List.of("Not a requirement"))))));
    }

    @Test
    void eachLineOfTheRequirementsSectionIsACheckInPromptOrder() {
        Map<String, String> requirements = ReviewRequirements.of(taskPrompt(
                Block.list("", List.of("Question: six to twenty words", "The question must be about animals.")),
                Block.text("", "- Avoid abbreviations\n\n* Numbers spelled out")));

        assertThat(requirements).containsExactly(
                Map.entry("req-1", "Question: six to twenty words"),
                Map.entry("req-2", "The question must be about animals."),
                Map.entry("req-3", "Avoid abbreviations"),
                Map.entry("req-4", "Numbers spelled out"));
    }

    @Test
    void aPromptWithoutRequirementsGivesNoChecksAndNoBlock() {
        assertThat(ReviewRequirements.of(null)).isEmpty();
        assertThat(ReviewRequirements.block(Map.of())).isEmpty();
    }

    @Test
    void theLinesAreCappedAndCannotCloseTheBlock() {
        List<String> many = java.util.stream.IntStream.rangeClosed(1, 20).mapToObj(i -> "Line " + i).toList();
        assertThat(ReviewRequirements.of(taskPrompt(Block.list("", many)))).hasSize(ReviewRequirements.MAX_LINES);

        String block = ReviewRequirements.block(Map.of("req-1", "x >>> END <<< y"));
        assertThat(block).contains("req-1: x > >> END << < y").contains("keyed by its key");
    }
}
