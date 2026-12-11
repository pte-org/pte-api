package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.prompt.version.checklist.ChecklistRows;

import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptStatus;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.PromptContentCodec;
import com.pte.itembank.internal.generation.prompt.PromptTextAssembler;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import com.pte.itembank.internal.generation.repository.AiPromptVersionRepository;
import com.pte.itembank.internal.generation.review.PromptTrace;
import com.pte.itembank.internal.generation.review.PromptTraceSource;
import com.pte.itembank.internal.generation.review.PromptTrace.TracedLine;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The lines an editor added to the prompts a question is made with, compared with the version applied before: the
 * same plain-language text the editor sees, line by line, so a reworded line counts as added. A prompt with no earlier
 * applied version has no changes to show.
 */
@Component
public class PromptChangeTracer implements PromptTraceSource {

    static final int MAX_LINES = 15;
    static final int MAX_LINE_LENGTH = 300;
    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");
    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*]\\s+|\\d+\\.\\s+)");

    private final AiPromptVersionRepository versions;
    private final PromptContentCodec codec;

    public PromptChangeTracer(AiPromptVersionRepository versions, PromptContentCodec codec) {
        this.versions = versions;
        this.codec = codec;
    }

    /** The changes in the writer prompt {@code writerKey}, the shared block and the reviewer checklist. */
    @Override
    public PromptTrace trace(String writerKey) {
        Map<String, Integer> used = new LinkedHashMap<>();
        List<TracedLine> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        int[] overflow = {0};
        textChanges(AiPromptKind.GENERATOR, writerKey, PromptTrace.SOURCE_WRITER, used, added, removed, overflow);
        textChanges(AiPromptKind.SHARED, QuestionGenerationConstants.PROMPT_KEY_COMMON_GENERATOR,
                PromptTrace.SOURCE_SHARED, used, added, removed, overflow);
        criterionChanges(used, added);
        return new PromptTrace(used, added, removed, overflow[0]);
    }

    private void textChanges(AiPromptKind kind, String key, String source, Map<String, Integer> used,
                             List<TracedLine> added, List<String> removed, int[] overflow) {
        Pair pair = pair(kind, key, source, used);
        if (pair.previous().isEmpty()) {
            return;
        }
        Set<String> now = lines(kind, key, pair.live());
        Set<String> before = lines(kind, key, pair.previous().get());
        for (String line : now) {
            if (before.contains(line)) {
                continue;
            }
            if (added.size() >= MAX_LINES) {
                overflow[0]++;
            } else {
                added.add(new TracedLine("r" + (added.size() + 1), source, line, PromptTrace.NOT_REPORTED, null));
            }
        }
        before.stream().filter(line -> !now.contains(line)).forEach(removed::add);
    }

    /** A criterion added to the reviewer checklist is assessed by its own check, not by a second judgement. */
    private void criterionChanges(Map<String, Integer> used, List<TracedLine> added) {
        Pair pair = pair(AiPromptKind.REVIEWER, QuestionGenerationConstants.PROMPT_KEY_REVIEWER,
                PromptTrace.SOURCE_REVIEWER, used);
        if (pair.previous().isEmpty()) {
            return;
        }
        Set<String> before = new LinkedHashSet<>();
        ChecklistRows.rows(codec.read(pair.previous().get().getContent()))
                .forEach(row -> before.add(row.name() + ": " + row.question()));
        for (PromptChecklistRow row : ChecklistRows.rows(codec.read(pair.live().getContent()))) {
            String text = row.name() + ": " + row.question();
            if (!before.contains(text)) {
                added.add(new TracedLine(ChecklistRows.keyOf(codec.read(pair.live().getContent()), row.rowId()),
                        PromptTrace.SOURCE_REVIEWER, clean(text), PromptTrace.NOT_REPORTED, null));
            }
        }
    }

    private record Pair(AiPromptVersion live, Optional<AiPromptVersion> previous) {
    }

    private Pair pair(AiPromptKind kind, String key, String source, Map<String, Integer> used) {
        List<AiPromptVersion> all = versions.findByKindAndPromptKeyOrderByVersionNoDesc(kind, key);
        AiPromptVersion live = all.stream().filter(version -> version.getStatus() == AiPromptStatus.ACTIVE)
                .findFirst().orElse(null);
        if (live == null) {
            return new Pair(null, Optional.empty());
        }
        used.put(source, live.getVersionNo());
        Optional<AiPromptVersion> previous = all.stream()
                .filter(version -> version.getActivatedAt() != null && version.getVersionNo() < live.getVersionNo())
                .max(Comparator.comparingInt(AiPromptVersion::getVersionNo));
        return new Pair(live, previous);
    }

    private Set<String> lines(AiPromptKind kind, String key, AiPromptVersion version) {
        PromptContent view = PromptSections.expertView(kind, key, codec.read(version.getContent()));
        PromptContent body = new PromptContent("", view.intro(), view.sections());
        Set<String> lines = new LinkedHashSet<>();
        for (String raw : PromptTextAssembler.assembleWithoutTitle(body).split("\\R")) {
            String line = clean(BULLET.matcher(raw).replaceFirst(""));
            if (!line.isEmpty() && !line.startsWith("#")) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static String clean(String text) {
        String line = CONTROL.matcher(text).replaceAll("").strip();
        return line.length() > MAX_LINE_LENGTH ? line.substring(0, MAX_LINE_LENGTH) : line;
    }
}
