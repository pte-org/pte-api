package com.pte.itembank.internal.generation.prompt.version.checklist;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.constant.PromptVersionConstants;
import com.pte.itembank.internal.generation.exception.AiPromptException;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptProposalRequest;
import com.pte.itembank.internal.generation.review.ReviewPromptContent;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reviewer checklist as rows of name and question. It is stored as "Name (key): question" lines, which the
 * reviewer and its parser read; an editor never sees or types the key. A line in any other form is kept as it is.
 */
public final class ChecklistRows {

    public static final String SECTION_ID = "checklist";
    private static final String DEFAULT_TITLE = "Your Review Checklist";
    private static final Pattern LINE = Pattern.compile("^\\s*(.+?)\\s*\\(([A-Za-z][A-Za-z0-9]*)\\)\\s*:\\s*(.*)$",
            Pattern.DOTALL);
    private static final Pattern FORBIDDEN_IN_NAME = Pattern.compile("[():\\p{Cntrl}]");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    static final int MAX_ROWS = 20;
    static final int MAX_NAME = 80;
    static final int MAX_QUESTION = 500;
    private static final Set<String> BUILT_IN = new HashSet<>(ReviewPromptContent.CHECKS.stream()
            .map(ReviewPromptContent.Check::key).toList());

    private record Line(String name, String key, String question) {
    }

    private ChecklistRows() {
    }

    /** The criteria an editor sees, in order. */
    public static List<PromptChecklistRow> rows(PromptContent stored) {
        return lines(stored).stream().map(ChecklistRows::parse).flatMap(Optional::stream)
                .map(line -> new PromptChecklistRow(rowId(line.key()), line.name(), line.question(),
                        BUILT_IN.contains(line.key()))).toList();
    }

    /**
     * {@code edited} with its checklist section rebuilt from {@code rows}: an existing row keeps its key, a new one gets
     * a fresh key, a removed one is dropped; a built-in criterion must stay and lines in another form are kept.
     */
    public static PromptContent applyRows(PromptContent edited, PromptContent stored, List<PromptChecklistRow> rows) {
        if (rows.size() > MAX_ROWS) {
            throw invalid(PromptVersionConstants.PROBLEM_CHECKLIST_TOO_MANY);
        }
        Map<String, String> keyByRowId = new HashMap<>();
        List<String> kept = new ArrayList<>();
        for (String text : lines(stored)) {
            Optional<Line> line = parse(text);
            if (line.isPresent()) {
                keyByRowId.put(rowId(line.get().key()), line.get().key());
            } else {
                kept.add(text);
            }
        }
        Set<String> taken = new HashSet<>(keyByRowId.values());
        Set<String> storedBuiltIns = new HashSet<>(taken);
        storedBuiltIns.retainAll(BUILT_IN);
        Set<String> used = new HashSet<>();
        List<String> lines = new ArrayList<>();
        for (PromptChecklistRow row : rows) {
            String name = clean(row.name());
            String question = clean(row.question());
            if (name.isEmpty() || question.isEmpty() || name.length() > MAX_NAME || question.length() > MAX_QUESTION
                    || FORBIDDEN_IN_NAME.matcher(name).find()) {
                throw invalid(PromptVersionConstants.PROBLEM_CHECKLIST_ROW);
            }
            String key = row.rowId() == null ? null : keyByRowId.get(row.rowId());
            if (key == null) {
                key = ChecklistKeys.newKey(name, union(taken, BUILT_IN));
                taken.add(key);
            }
            used.add(key);
            lines.add(name + " (" + key + "): " + question);
        }
        if (!used.containsAll(storedBuiltIns)) {
            throw invalid(PromptVersionConstants.PROBLEM_CHECKLIST_BUILT_IN);
        }
        lines.addAll(kept);
        String title = section(stored).map(PromptContent.Section::title).orElse(DEFAULT_TITLE);
        List<PromptContent.Section> sections = new ArrayList<>();
        sections.add(new PromptContent.Section(SECTION_ID, title, List.of(Block.list("", lines))));
        edited.sections().stream().filter(section -> !SECTION_ID.equals(section.id())).forEach(sections::add);
        return new PromptContent(edited.title(), edited.intro(), sections);
    }

    /**
     * The rows a save asks for: the ones it sent, or the stored ones when it sent none (an editor that saves only the
     * other sections must not lose the checklist). A request carrying the keyed lines itself keeps them.
     */
    public static List<PromptChecklistRow> requested(PromptProposalRequest request, PromptContent stored) {
        if (request.checklist() != null) {
            return request.checklist();
        }
        return section(request.content()).map(sent -> rows(request.content())).orElseGet(() -> rows(stored));
    }

    /** The key a stored criterion is answered under, found from its row id; the row id itself when unknown. */
    public static String keyOf(PromptContent stored, String rowId) {
        return lines(stored).stream().map(ChecklistRows::parse).flatMap(Optional::stream).map(Line::key)
                .filter(key -> rowId(key).equals(rowId)).findFirst().orElse(rowId);
    }

    /** An opaque, stable handle for a stored criterion that does not reveal its key. */
    public static String rowId(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return "row-" + HexFormat.of().formatHex(digest, 0, 6);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static List<String> lines(PromptContent content) {
        return section(content).stream().flatMap(section -> section.blocks().stream())
                .filter(block -> block.type() == PromptDocument.BlockType.LIST)
                .flatMap(block -> block.items().stream()).toList();
    }

    private static Optional<PromptContent.Section> section(PromptContent content) {
        return content.sections().stream().filter(section -> SECTION_ID.equals(section.id())).findFirst();
    }

    private static Optional<Line> parse(String text) {
        Matcher matcher = LINE.matcher(text);
        return matcher.matches()
                ? Optional.of(new Line(matcher.group(1).trim(), matcher.group(2), matcher.group(3).trim()))
                : Optional.empty();
    }

    private static String clean(String text) {
        return text == null ? "" : CONTROL.matcher(text).replaceAll("").strip();
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new HashSet<>(a);
        all.addAll(b);
        return all;
    }

    private static AiPromptException invalid(String message) {
        return new AiPromptException(HttpStatus.BAD_REQUEST, PromptVersionConstants.CONTENT_INVALID, message);
    }
}
