package com.pte.itembank.internal.generation.llm;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.PromptSections;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The sections of a writer prompt an editor writes, other than Requirements (whose lines are listed one by one), by
 * title: the live view lists them under the prompt step, so a section an editor adds is seen to reach the writer.
 */
final class EditorSections {

    private static final String REQUIREMENTS = "requirements";
    static final int MAX_TEXT = 500;

    private EditorSections() {
    }

    static Map<String, String> of(String promptKey, PromptContent content) {
        Map<String, String> sections = new LinkedHashMap<>();
        if (content == null) {
            return sections;
        }
        content.sections().stream()
                .filter(section -> !REQUIREMENTS.equals(section.id()))
                .filter(section -> PromptSections.isExpert(AiPromptKind.GENERATOR, promptKey, section))
                .forEach(section -> {
                    String text = section.blocks().stream().map(EditorSections::text)
                            .filter(part -> !part.isBlank()).collect(Collectors.joining("\n"));
                    if (!text.isBlank()) {
                        sections.putIfAbsent(section.title(), text.length() > MAX_TEXT
                                ? text.substring(0, MAX_TEXT) : text);
                    }
                });
        return sections;
    }

    /**
     * The opening of the prompt, before its first section: written by an editor too (it may be all they left), so the
     * live view shows it with the sections. Empty when there is none.
     */
    static String introOf(PromptContent content) {
        if (content == null) {
            return "";
        }
        String intro = content.intro().stream().filter(PromptDocument.Block::sentToAi).map(EditorSections::text)
                .filter(part -> !part.isBlank()).collect(Collectors.joining("\n"));
        return intro.length() > MAX_TEXT ? intro.substring(0, MAX_TEXT) : intro;
    }

    private static String text(PromptDocument.Block block) {
        return switch (block.type()) {
            case TEXT, CODE -> block.text() == null ? "" : block.text().strip();
            case LIST -> block.items().stream().map(item -> "- " + item.strip()).collect(Collectors.joining("\n"));
            default -> "";
        };
    }
}
