package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.prompt.version.checklist.ChecklistRows;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.PromptTextAssembler;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which sections of a prompt an editor sees. Writer, shared, reviewer and scoring prompts are split: the plain-language
 * sections (EXPERT) are shown and edited; the sections the code depends on (output fields, tokens, fixed rules) are
 * SYSTEM, never sent to a browser and never changed by an edit. Every section the application ships is listed as one
 * or the other, so a newly shipped section has to be classified before it reaches an editor. A section an editor
 * created is expert unless it carries output fields or a token.
 */
public final class PromptSections {

    public static final String USAGE_WRITE = "WRITE";
    public static final String USAGE_WRITE_AND_REVIEW = "WRITE_AND_REVIEW";
    public static final String USAGE_REVIEW = "REVIEW";
    public static final String USAGE_SCORE = "SCORE";

    private static final Set<String> WRITER_EXPERT = Set.of("requirements", "task-structure", "field-notes",
            "chart-type-rules");
    private static final Set<String> WRITER_SYSTEM = Set.of("output", "instructions", "cefr-difficulty",
            "image-settings", "validation-rules-enforced-after-generation");
    private static final Set<String> SHARED_EXPERT = Set.of("guidelines", "answer-hint-style");
    private static final Set<String> SHARED_SYSTEM = Set.of("context", "topic-hint", "json-format", "answer-hints");
    private static final Set<String> REVIEWER_EXPERT = Set.of("checklist");
    private static final Set<String> REVIEWER_SYSTEM = Set.of("judging", "student-hints", "hidden-data", "output",
            "task-requirements", "checklist-answers");
    private static final Set<String> SCORER_EXPERT = Set.of("role", "listen", "notes", "feedback");
    private static final Set<String> SCORER_SYSTEM = Set.of("levels", "guard");
    /**
     * System sections an editor still reads, never changes: a scoring prompt's levels come from the rubric version
     * (shown as its traits, with the way to the rubric page). The guard stays hidden.
     */
    private static final Set<String> SCORER_SHOWN = Set.of("levels");

    private static final Map<AiPromptKind, Set<String>> EXPERT = Map.of(AiPromptKind.GENERATOR, WRITER_EXPERT,
            AiPromptKind.SHARED, SHARED_EXPERT, AiPromptKind.SCORER, SCORER_EXPERT);
    private static final Map<AiPromptKind, Set<String>> SYSTEM = Map.of(AiPromptKind.GENERATOR, WRITER_SYSTEM,
            AiPromptKind.SHARED, SHARED_SYSTEM, AiPromptKind.SCORER, SCORER_SYSTEM);

    private PromptSections() {
    }

    /** True for the prompts whose editor shows the plain-language sections only. */
    public static boolean split(AiPromptKind kind, String promptKey) {
        return switch (kind) {
            case GENERATOR, SHARED, SCORER -> true;
            case REVIEWER -> QuestionGenerationConstants.PROMPT_KEY_REVIEWER.equals(promptKey);
            default -> false;
        };
    }

    /** The section ids the application ships as expert content for this prompt. */
    public static Set<String> shippedExpert(AiPromptKind kind, String promptKey) {
        return kind == AiPromptKind.REVIEWER ? REVIEWER_EXPERT : EXPERT.getOrDefault(kind, Set.of());
    }

    /** The section ids the application ships as system content for this prompt. */
    public static Set<String> shippedSystem(AiPromptKind kind, String promptKey) {
        return kind == AiPromptKind.REVIEWER ? REVIEWER_SYSTEM : SYSTEM.getOrDefault(kind, Set.of());
    }

    /** Whether an editor may see and change this section of a split prompt. */
    public static boolean isExpert(AiPromptKind kind, String promptKey, PromptContent.Section section) {
        // Output fields and tokens are read or filled by code: such a section is never an editor's, whatever its id.
        boolean machineContent = section.blocks().stream()
                .anyMatch(block -> block.type() == PromptDocument.BlockType.FIELDS)
                || !PromptTextAssembler.placeholdersOf(PromptTextAssembler.assemble(
                        new PromptContent("", List.of(), List.of(section)))).isEmpty();
        // A section the application does not ship was created by an editor and stays theirs.
        return !machineContent && !shippedSystem(kind, promptKey).contains(section.id());
    }

    /** What the editor is shown: the title, the intro and the expert sections; unchanged for prompts not split. */
    public static PromptContent expertView(AiPromptKind kind, String promptKey, PromptContent content) {
        if (!split(kind, promptKey)) {
            return content;
        }
        // The reviewer checklist is exchanged as name/question rows (ChecklistRows), never as its keyed lines.
        return new PromptContent(content.title(), content.intro(), content.sections().stream()
                .filter(section -> isExpert(kind, promptKey, section) || isShownLocked(kind, section.id()))
                .filter(section -> kind != AiPromptKind.REVIEWER || !ChecklistRows.SECTION_ID.equals(section.id()))
                .toList());
    }

    /** A system section the editor is shown read-only; what an edit sends for it is ignored. */
    public static boolean isShownLocked(AiPromptKind kind, String sectionId) {
        return kind == AiPromptKind.SCORER && SCORER_SHOWN.contains(sectionId);
    }

    /** Ids of the sections the editor shows read-only, for the workspace of a split prompt. */
    public static List<String> shownLockedIds(AiPromptKind kind) {
        return kind == AiPromptKind.SCORER ? List.of("levels") : List.of();
    }

    /** The pipeline step that reads this prompt's expert sections. */
    public static String usage(AiPromptKind kind, String sectionId) {
        return switch (kind) {
            case REVIEWER -> USAGE_REVIEW;
            case SCORER -> USAGE_SCORE;
            case GENERATOR -> "requirements".equals(sectionId) ? USAGE_WRITE_AND_REVIEW : USAGE_WRITE;
            default -> USAGE_WRITE;
        };
    }
}
