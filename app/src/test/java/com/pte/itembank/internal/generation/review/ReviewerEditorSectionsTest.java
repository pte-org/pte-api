package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewerEditorSectionsTest {

    private static PromptContent withEditorSections(PromptContent.Section... added) {
        List<PromptContent.Section> sections = new ArrayList<>(ReviewPromptDefaults.content().sections());
        sections.addAll(1, List.of(added));
        return new PromptContent("Reviewer", List.of(), sections);
    }

    @Test
    void everySectionAnEditorAddedIsACheckOfItsOwnApartFromTheWritersRequirements() {
        PromptContent prompt = withEditorSections(
                new PromptContent.Section("note", "Note", List.of(Block.text("", "Topic must be Technology"))),
                new PromptContent.Section("style", "House style", List.of(Block.list("", List.of("British spelling",
                        "No brand names")))));

        assertThat(ReviewerEditorSections.of(prompt)).containsExactly(
                Map.entry("note-1", "Note: Topic must be Technology"),
                Map.entry("note-2", "House style: - British spelling\n- No brand names"));
    }

    @Test
    void theShippedPromptChecklistAndEmptySectionsGiveNone() {
        assertThat(ReviewerEditorSections.of(ReviewPromptDefaults.content())).isEmpty();
        assertThat(ReviewerEditorSections.of(withEditorSections(
                new PromptContent.Section("empty", "Empty", List.of(Block.text("", "  ")))))).isEmpty();
        assertThat(ReviewerEditorSections.of(null)).isEmpty();
    }

    @Test
    void aSectionWithATokenStaysTheSystemsAndIsNotAsked() {
        PromptContent prompt = withEditorSections(
                new PromptContent.Section("mine", "Mine", List.of(Block.text("", "Level is {cefr}"))));

        assertThat(ReviewerEditorSections.of(prompt)).isEmpty();
    }

    @Test
    void theReviewersOpeningIsWhatTheEditorWroteThere() {
        assertThat(ReviewerEditorSections.introOf(ReviewPromptDefaults.content()))
                .isEqualTo(ReviewPromptContent.ROLE);
        assertThat(ReviewerEditorSections.introOf(new PromptContent("Reviewer", List.of(Block.text("", "hihi")),
                List.of()))).isEqualTo("hihi");
        assertThat(ReviewerEditorSections.introOf(null)).isEmpty();
    }
}
