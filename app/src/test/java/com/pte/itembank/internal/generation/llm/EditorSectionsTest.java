package com.pte.itembank.internal.generation.llm;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EditorSectionsTest {

    @Test
    void anAddedSectionIsListedByTitleAndRequirementsAndSystemSectionsAreNot() {
        PromptContent prompt = new PromptContent("Answer Short Question", List.of(), List.of(
                new PromptContent.Section("requirements", "Requirements", List.of(Block.list("", List.of("Short")))),
                new PromptContent.Section("hahah", "hahah", List.of(Block.text("", "Hihihihi"))),
                new PromptContent.Section("notes", "Topic notes", List.of(Block.list("", List.of("Animals", "Sea")))),
                new PromptContent.Section("output", "Output", List.of(Block.text("", "JSON only")))));

        Map<String, String> sections = EditorSections.of("ANSWER_SHORT_QUESTION", prompt);

        assertThat(sections).containsExactly(Map.entry("hahah", "Hihihihi"),
                Map.entry("Topic notes", "- Animals\n- Sea"));
    }

    @Test
    void noPromptListsNothing() {
        assertThat(EditorSections.of("ANSWER_SHORT_QUESTION", null)).isEmpty();
        assertThat(EditorSections.introOf(null)).isEmpty();
    }

    @Test
    void theOpeningAnEditorWroteIsListedEvenWhenItIsAllThatIsLeft() {
        PromptContent prompt = new PromptContent("Describe Image (Picture)", List.of(Block.text("", "hihi")), List.of(
                new PromptContent.Section("output", "Output", List.of(Block.text("", "JSON only")))));

        assertThat(EditorSections.introOf(prompt)).isEqualTo("hihi");
        assertThat(EditorSections.of("DESCRIBE_IMAGE_PICTURE", prompt)).isEmpty();
    }
}
