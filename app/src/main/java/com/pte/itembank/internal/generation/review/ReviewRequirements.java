package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.internal.generation.prompt.PromptContent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Each line of the Requirements section of a task prompt, as a check of its own: the reviewer answers every line
 * under its key, the live view shows it as a criterion and a question that fails one is written again.
 */
public final class ReviewRequirements {

    /** The section an editor writes the requirements of a task type in. */
    static final String SECTION_ID = "requirements";
    /** The prefix of a requirement's check key; an editor's criterion key is camelCase, so the two never meet. */
    static final String KEY_PREFIX = "req-";
    static final int MAX_LINES = 15;
    static final int MAX_LINE = 300;
    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*•]|\\d+[.)])\\s+");
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private ReviewRequirements() {
    }

    /** The requirement lines of {@code taskPrompt} by check key, in prompt order; empty when it has none. */
    public static Map<String, String> of(PromptContent taskPrompt) {
        Map<String, String> requirements = new LinkedHashMap<>();
        if (taskPrompt == null) {
            return requirements;
        }
        taskPrompt.sections().stream()
                .filter(section -> SECTION_ID.equals(section.id()))
                .flatMap(section -> section.blocks().stream())
                .flatMap(ReviewRequirements::lines)
                .map(line -> BULLET.matcher(line).replaceFirst("").strip())
                .filter(line -> !line.isEmpty())
                .limit(MAX_LINES)
                .forEach(line -> requirements.put(KEY_PREFIX + (requirements.size() + 1),
                        line.length() > MAX_LINE ? line.substring(0, MAX_LINE) : line));
        return requirements;
    }

    /**
     * The block that asks the reviewer to answer each requirement as a check; empty when there is none. The text is
     * an editor's, so a run of angle brackets in it cannot close the block.
     */
    static String block(Map<String, String> requirements) {
        if (requirements.isEmpty()) {
            return "";
        }
        StringBuilder block = new StringBuilder("\n<<< TASK REQUIREMENTS TO CHECK >>>\n");
        requirements.forEach((key, text) -> block.append("- ").append(key).append(": ")
                .append(text.replace("<<<", "<< <").replace(">>>", "> >>")).append('\n'));
        block.append("<<< END REQUIREMENTS >>>\n")
                .append("In checks, also return one entry for each requirement above, keyed by its key (for example ")
                .append("\"req-1\"): ok is true when the question meets it and false when it breaks it. A question ")
                .append("that breaks a requirement is a FAIL. If a requirement cannot be judged from the draft ")
                .append("(empty, nonsense, or about the writer's own output format), return ")
                .append("{\"ok\": true, \"applicable\": false, \"note\": \"why\"} for it.\n");
        return block.toString();
    }

    private static Stream<String> lines(PromptDocument.Block block) {
        return switch (block.type()) {
            case LIST -> block.items().stream();
            case TEXT -> LINE_BREAK.splitAsStream(block.text() == null ? "" : block.text());
            default -> Stream.empty();
        };
    }
}
