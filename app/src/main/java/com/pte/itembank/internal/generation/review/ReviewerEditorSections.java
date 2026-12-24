package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.PromptSections;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Every section an editor added to the reviewer prompt (a note, a topic rule, under any title), as a requirement of
 * its own. As free text the reviewer read it but nothing counted it, so a draft that broke it still passed; answered
 * under a requirement key, breaking it fails the question like any other requirement.
 */
final class ReviewerEditorSections {

    /**
     * The prefix of a section's check key. It differs from the writer's {@code req-}: the review screens show the
     * criteria an editor set in the reviewer prompt and keep the writer prompt's requirements to the pipeline.
     */
    static final String KEY_PREFIX = "note-";
    /** The section that holds the named criteria: they are answered under their own keys already. */
    private static final String CHECKLIST_SECTION = "checklist";
    static final int MAX_SECTIONS = 10;
    static final int MAX_TEXT = 500;
    private static final String TITLE_SEPARATOR = ": ";
    private static final String LINE = "\n";
    private static final String BULLET = "- ";

    private ReviewerEditorSections() {
    }

    /** The editor's sections of {@code reviewerPrompt} by check key, in prompt order; empty when the editor added none. */
    static Map<String, String> of(PromptContent reviewerPrompt) {
        Map<String, String> sections = new LinkedHashMap<>();
        if (reviewerPrompt == null) {
            return sections;
        }
        reviewerPrompt.sections().stream()
                .filter(section -> !CHECKLIST_SECTION.equals(section.id()))
                .filter(section -> PromptSections.isExpert(AiPromptKind.REVIEWER,
                        QuestionGenerationConstants.PROMPT_KEY_REVIEWER, section))
                .map(ReviewerEditorSections::textOf)
                .filter(text -> !text.isBlank())
                .limit(MAX_SECTIONS)
                .forEach(text -> sections.put(KEY_PREFIX + (sections.size() + 1),
                        text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text));
        return sections;
    }

    /**
     * The opening of the reviewer prompt, before its first section: an editor writes it (the reviewer's role), so the
     * live view shows it with the review. Empty when there is none.
     */
    static String introOf(PromptContent reviewerPrompt) {
        if (reviewerPrompt == null) {
            return "";
        }
        String intro = reviewerPrompt.intro().stream().filter(PromptDocument.Block::sentToAi)
                .map(ReviewerEditorSections::blockText).filter(part -> !part.isBlank()).collect(Collectors.joining(LINE));
        return intro.length() > MAX_TEXT ? intro.substring(0, MAX_TEXT) : intro;
    }

    /** "Title: body", or the body alone when the title is blank or the body is empty. */
    private static String textOf(PromptContent.Section section) {
        String body = section.blocks().stream()
                .filter(PromptDocument.Block::sentToAi)
                .map(ReviewerEditorSections::blockText)
                .filter(part -> !part.isBlank())
                .collect(Collectors.joining(LINE));
        if (body.isBlank()) {
            return "";
        }
        String title = section.title() == null ? "" : section.title().strip();
        return title.isEmpty() ? body : title + TITLE_SEPARATOR + body;
    }

    private static String blockText(PromptDocument.Block block) {
        return switch (block.type()) {
            case TEXT, CODE -> block.text() == null ? "" : block.text().strip();
            case LIST -> block.items().stream().map(String::strip).filter(item -> !item.isEmpty())
                    .map(item -> BULLET + item).collect(Collectors.joining(LINE));
            default -> "";
        };
    }
}
