package com.pte.itembank.internal.generation.prompt.version.checklist;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.constant.PromptVersionConstants;
import com.pte.itembank.internal.generation.exception.AiPromptException;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptProposalRequest;
import com.pte.itembank.internal.generation.review.ReviewChecklist;
import com.pte.itembank.internal.generation.review.ReviewPromptContent;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reviewer checklist as rows of name and question. It is stored as "Name (key): question" lines, which the
 * reviewer and its parser read; an editor never sees or types the key. A line in any other form (written before the
 * rows existed) is still a criterion the reviewer answers, so it is shown as a row too and saved in the keyed form.
 */
public final class ChecklistRows {

    public static final String SECTION_ID = "checklist";
    private static final String DEFAULT_TITLE = "Your Review Checklist";
    static final String NO_CRITERIA = "There are no review criteria: questions are kept without a review.";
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
        return criteria(stored).stream()
                .map(line -> new PromptChecklistRow(rowId(line.key()), line.name(), line.question(),
                        BUILT_IN.contains(line.key()))).toList();
    }

    /**
     * {@code edited} with its checklist section rebuilt from {@code rows}: an existing row keeps its key, a new one gets
     * a fresh key, a removed one is dropped (a built-in one too). With no criterion left the section says so in text,
     * and no question is reviewed.
     */
    public static PromptContent applyRows(PromptContent edited, PromptContent stored, List<PromptChecklistRow> rows) {
        if (rows.size() > MAX_ROWS) {
            throw invalid(PromptVersionConstants.PROBLEM_CHECKLIST_TOO_MANY);
        }
        Map<String, String> keyByRowId = new HashMap<>();
        criteria(stored).forEach(line -> keyByRowId.put(rowId(line.key()), line.key()));
        Set<String> taken = new HashSet<>(keyByRowId.values());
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
            lines.add(name + " (" + key + "): " + question);
        }
        String title = section(stored).map(PromptContent.Section::title).orElse(DEFAULT_TITLE);
        // A list cannot be empty, and a missing section would bring the built-in criteria back: say there are none.
        Block block = lines.isEmpty() ? Block.text("", NO_CRITERIA) : Block.list("", lines);
        List<PromptContent.Section> sections = new ArrayList<>();
        sections.add(new PromptContent.Section(SECTION_ID, title, List.of(block)));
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
        return criteria(stored).stream().map(Line::key)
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

    /** Every stored criterion once, in order: keyed lines as written, any other line under the key the reviewer uses. */
    private static List<Line> criteria(PromptContent stored) {
        Map<String, Line> byKey = new LinkedHashMap<>();
        for (String text : lines(stored)) {
            parse(text).or(() -> unkeyed(text)).ifPresent(line -> byKey.putIfAbsent(line.key(), line));
        }
        return List.copyOf(byKey.values());
    }

    /** A line without "(key)": its words before a colon are the name, the rest (or the whole line) the question. */
    private static Optional<Line> unkeyed(String text) {
        String key = ReviewChecklist.keyOf(text);
        String line = clean(text);
        if (key.isEmpty() || line.isEmpty()) {
            return Optional.empty();
        }
        int colon = line.indexOf(':');
        String name = FORBIDDEN_IN_NAME.matcher(colon > 0 ? line.substring(0, colon) : line).replaceAll(" ").strip();
        String question = colon > 0 && !line.substring(colon + 1).isBlank() ? line.substring(colon + 1).strip() : line;
        name = name.isEmpty() ? key : name.length() > MAX_NAME ? name.substring(0, MAX_NAME).strip() : name;
        question = question.length() > MAX_QUESTION ? question.substring(0, MAX_QUESTION) : question;
        return Optional.of(new Line(name, key, question));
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
