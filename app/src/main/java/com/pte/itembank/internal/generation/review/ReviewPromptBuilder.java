package com.pte.itembank.internal.generation.review;

import com.pte.itembank.GenerationRubricTraits;
import com.pte.itembank.PromptDocument;
import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.internal.generation.draft.AnswerHint;
import com.pte.itembank.internal.generation.draft.ItemDraft;
import com.pte.itembank.internal.generation.prompt.PictureSettings;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.PromptFieldsJson;
import com.pte.itembank.internal.generation.prompt.PromptRegistry;
import com.pte.itembank.internal.generation.prompt.PromptTextAssembler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds system and user prompts for the Reviewer role. Context is independent from the Generator:
 * includes task spec, rubric traits, CEFR descriptions, and the draft in delimiters.
 * No generator prompt, reasoning, or intermediate steps appear here.
 */
@Component
public class ReviewPromptBuilder {

    private static final JsonMapper DRAFT_WRITER = JsonMapper.builder().build();

    private static final String CONTEXT_FORMAT = "## Task Type%n%s%n%n## Scoring Rubric Traits%n%s%n%n%s";
    private static final String NO_TRAITS = "This task type has no scoring rubric traits.";
    private static final String NO_REQUIREMENTS = "This task type has no further requirements.";
    /**
     * Asked of every review in the user prompt, which the code writes for each question: the writer is given the fix
     * to act on, so a vague one or one that only names a conflict leaves it nothing to change.
     */
    static final String FIX_SUGGESTION_RULE = "When the verdict is FAIL, write fixSuggestion as concrete instructions "
            + "for the writer: for each failed check, say what to change in the draft. If checks or notes conflict, do "
            + "not only point out the conflict: propose one draft direction that satisfies as many of them as possible "
            + "at once (for example, a scene that combines the required topics).\n";
    /** The reply example as the model receives it from the shipped Output section (an editor cannot change it). */
    private static final String SHIPPED_REPLY_EXAMPLE = PromptFieldsJson.compose(ReviewPromptContent.OUTPUT_FIELDS);

    private final GenerationRubricTraits rubricTraits;
    private final PromptRegistry promptRegistry;

    public ReviewPromptBuilder(GenerationRubricTraits rubricTraits, PromptRegistry promptRegistry) {
        this.rubricTraits = rubricTraits;
        this.promptRegistry = promptRegistry;
    }

    /**
     * Builds the system prompt for review from the prompt in use (the shipped one when none is stored), with the task
     * type, its rubric traits and, where the prompt places {@code {taskRequirements}}, the requirements of the task
     * type's prompt in use filled in. Every instruction is in the editable prompt; none is added behind it.
     */
    public String buildSystemPrompt(String taskTypeKey) {
        return buildSystemPrompt(taskTypeKey, taskTypeKey);
    }

    /**
     * As {@link #buildSystemPrompt(String)}, with the requirements taken from the writer prompt {@code promptKey}: a
     * Describe Image picture is written from its own prompt, not the chart one.
     */
    public String buildSystemPrompt(String taskTypeKey, String promptKey) {
        String prompt = render(promptRegistry.reviewerPrompt().orElseGet(ReviewPromptDefaults::text), taskTypeKey,
                promptKey);
        // The reply example names the criteria in use, so a removed built-in criterion is no longer asked for.
        return withCriteria(prompt, checklistKeys());
    }

    /** The prompt with its reply example naming {@code keys} as the checks instead of the six built-in ones. */
    static String withCriteria(String prompt, List<String> keys) {
        if (keys.isEmpty()) {
            return prompt;
        }
        List<String> fields = new java.util.ArrayList<>(ReviewPromptContent.OUTPUT_FIELDS);
        fields.set(1, "checks: " + ReviewPromptContent.checksExample(keys));
        return prompt.replace(SHIPPED_REPLY_EXAMPLE, PromptFieldsJson.compose(fields));
    }

    /** The opening an editor wrote for the reviewer prompt in use (the reviewer's role); empty when there is none. */
    public String reviewerIntro() {
        return ReviewerEditorSections.introOf(
                promptRegistry.reviewerContent().orElseGet(ReviewPromptDefaults::content));
    }

    /** The names the editor gave the criteria of the reviewer prompt in use, by the key the reviewer answers with. */
    public Map<String, String> checklistNames() {
        return ReviewChecklist.names(promptRegistry.reviewerContent().orElseGet(ReviewPromptDefaults::content));
    }

    /** The criteria of the reviewer prompt in use, as the keys the reviewer answers with. */
    public List<String> checklistKeys() {
        return ReviewChecklist.keys(promptRegistry.reviewerContent().orElseGet(ReviewPromptDefaults::content));
    }

    /**
     * What the reviewer answers as requirements, by check key: each line of the Requirements section of the writer
     * prompt {@code promptKey} in use, then each section an editor added to the reviewer prompt in use.
     */
    public Map<String, String> requirements(String promptKey) {
        Map<String, String> requirements = ReviewRequirements.of(promptRegistry.generatorContent(promptKey).orElse(null));
        requirements.putAll(ReviewerEditorSections.of(
                promptRegistry.reviewerContent().orElseGet(ReviewPromptDefaults::content)));
        return requirements;
    }

    /** The task type's prompt in use without its output fields: what every question of the type has to meet. */
    private Optional<String> taskRequirements(String taskTypeKey) {
        return promptRegistry.generatorContent(taskTypeKey)
                .map(PictureSettings::withoutSettings)
                .map(content -> new PromptContent(content.title(), content.intro(), content.sections().stream()
                        .filter(section -> section.blocks().stream()
                                .noneMatch(block -> block.type() == PromptDocument.BlockType.FIELDS))
                        .toList()))
                .map(PromptTextAssembler::assembleWithoutTitle)
                .filter(text -> !text.isBlank());
    }

    /**
     * A reviewer prompt text with the task type and its rubric traits filled in: where the prompt names them with
     * {@code {taskType}} and {@code {rubricTraits}}, otherwise as a block in front of it.
     */
    public String render(String template, String taskTypeKey) {
        return render(template, taskTypeKey, taskTypeKey);
    }

    /** As {@link #render(String, String)}, with {@code {taskRequirements}} filled from the writer prompt {@code promptKey}. */
    public String render(String template, String taskTypeKey, String promptKey) {
        boolean placed = template.contains(ReviewPromptDefaults.TASK_TYPE_TOKEN)
                || template.contains(ReviewPromptDefaults.RUBRIC_TRAITS_TOKEN);
        String traits = traitsText(taskTypeKey);
        String filled = template.replace(ReviewPromptContent.TASK_REQUIREMENTS_TOKEN,
                        taskRequirements(promptKey).orElse(NO_REQUIREMENTS))
                .replace(ReviewPromptDefaults.TASK_TYPE_TOKEN, taskTypeKey)
                .replace(ReviewPromptDefaults.RUBRIC_TRAITS_TOKEN, traits);
        return placed ? filled : String.format(CONTEXT_FORMAT, taskTypeKey, traits, filled);
    }

    private String traitsText(String taskTypeKey) {
        Optional<GenerationRubricTraits.TaskTraitInfo> rubric = rubricTraits.find(taskTypeKey);
        if (rubric.isEmpty()) {
            return NO_TRAITS;
        }
        StringBuilder sb = new StringBuilder();
        for (GenerationRubricTraits.TraitInfo trait : rubric.get().traits()) {
            int maxScore = trait.maxScore() != null ? trait.maxScore() : 5; // default for per-word
            sb.append(String.format("### %s (0-%d)%n", trait.displayNameEn(), maxScore));
            for (GenerationRubricTraits.LevelDescriptor level : trait.levels()) {
                if (level.text() != null) {
                    sb.append(String.format("- %d: %s%n", level.level(), level.text()));
                }
            }
            sb.append(System.lineSeparator());
        }
        return sb.toString().strip();
    }

    /**
     * Builds the user prompt for review. Includes the draft in delimiters and any fix suggestions from a previous attempt.
     */
    public String buildUserPrompt(ItemDraft draft, CefrLevel cefrLevel, String fixSuggestion) {
        return buildUserPrompt(draft, null, cefrLevel, fixSuggestion);
    }

    /** The user prompt with the item's student hints as data; the reviewer prompt says how to judge them. */
    public String buildUserPrompt(ItemDraft draft, AnswerHint hint, CefrLevel cefrLevel, String fixSuggestion) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Review this %s question for target CEFR %s:%n%n",
            draft.getClass().getSimpleName(), cefrLevel.name()));

        // Draft in delimiters
        sb.append("<<< QUESTION DRAFT >>>\n");
        sb.append(draftToJson(draft)).append("\n");
        sb.append("<<< END DRAFT >>>\n\n");
        if (hint != null && (hint.vi() != null || hint.en() != null)) {
            sb.append("<<< STUDENT HINTS >>>\n");
            sb.append(neutralise(DRAFT_WRITER.writeValueAsString(hint))).append("\n");
            sb.append("<<< END HINTS >>>\n\n");
        }

        if (fixSuggestion != null && !fixSuggestion.isBlank()) {
            sb.append("Previous attempt feedback:\n");
            sb.append(fixSuggestion).append("\n\n");
        }

        sb.append("Provide your verdict and feedback.\n");
        sb.append(FIX_SUGGESTION_RULE);

        return sb.toString();
    }

    /**
     * The whole draft (passage, options, correct answers, slots, transcript, data...) as JSON: the reviewer must judge
     * the content itself, not a summary of it. The draft markers are neutralised so generated text cannot close the
     * data block and pose as instructions.
     */
    private String draftToJson(ItemDraft draft) {
        return neutralise(DRAFT_WRITER.writeValueAsString(draft));
    }

    private static String neutralise(String json) {
        // A run of three angle brackets would close or open a delimiter: break every such run with a space.
        return json.replace("<<<", "<< <").replace(">>>", "> >>");
    }
}
