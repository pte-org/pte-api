package com.pte.itembank.internal.generation.review;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.internal.generation.prompt.PromptContent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The criteria of the reviewer prompt in use, as the keys the reviewer answers with: the name in parentheses of each
 * checklist line, or a camelCase name made from the words before the colon. The live view shows them all before the
 * reviewer has answered, including criteria an editor added.
 */
public final class ReviewChecklist {

    private static final String CHECKLIST_SECTION = "checklist";
    private static final Pattern KEY_IN_PARENTHESES = Pattern.compile("\\(([A-Za-z][A-Za-z0-9]*)\\)");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9]+");
    private static final int MAX_NAME_WORDS = 4;

    private ReviewChecklist() {
    }

    /**
     * The keys in checklist order. A prompt without a checklist section is answered with the built-in ones; a section
     * left with no criterion gives none, and then no question is reviewed.
     */
    public static List<String> keys(PromptContent reviewerPrompt) {
        boolean hasSection = reviewerPrompt != null && reviewerPrompt.sections().stream()
                .anyMatch(section -> CHECKLIST_SECTION.equals(section.id()));
        Set<String> keys = new LinkedHashSet<>();
        if (!hasSection) {
            ReviewPromptContent.CHECKS.forEach(check -> keys.add(check.key()));
            return new ArrayList<>(keys);
        }
        reviewerPrompt.sections().stream()
                .filter(section -> CHECKLIST_SECTION.equals(section.id()))
                .flatMap(section -> section.blocks().stream())
                .filter(block -> block.type() == PromptDocument.BlockType.LIST)
                .flatMap(block -> block.items().stream())
                .map(ReviewChecklist::keyOf)
                .filter(key -> !key.isEmpty())
                .forEach(keys::add);
        return new ArrayList<>(keys);
    }

    /**
     * Each criterion's name as the editor wrote it (the words before the colon, without a key in parentheses), by the
     * key it is answered under: what a person reads, where the key is the model's.
     */
    public static java.util.Map<String, String> names(PromptContent reviewerPrompt) {
        java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
        if (reviewerPrompt == null) {
            return names;
        }
        reviewerPrompt.sections().stream()
                .filter(section -> CHECKLIST_SECTION.equals(section.id()))
                .flatMap(section -> section.blocks().stream())
                .filter(block -> block.type() == PromptDocument.BlockType.LIST)
                .flatMap(block -> block.items().stream())
                .forEach(line -> {
                    String key = keyOf(line);
                    String head = line.contains(":") ? line.substring(0, line.indexOf(':')) : line;
                    String name = KEY_IN_PARENTHESES.matcher(head).replaceAll("").replaceFirst("^\\s*[-*•]\\s*", "")
                            .strip();
                    if (!key.isEmpty() && !name.isEmpty()) {
                        names.putIfAbsent(key, name);
                    }
                });
        return names;
    }

    /** The key a checklist line is answered under. */
    public static String keyOf(String line) {
        String head = line.contains(":") ? line.substring(0, line.indexOf(':')) : line;
        Matcher named = KEY_IN_PARENTHESES.matcher(head);
        if (named.find()) {
            return named.group(1);
        }
        StringBuilder key = new StringBuilder();
        Matcher word = WORD.matcher(head);
        for (int count = 0; word.find() && count < MAX_NAME_WORDS; count++) {
            String part = word.group().toLowerCase(Locale.ROOT);
            key.append(count == 0 ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1));
        }
        return key.toString();
    }
}
