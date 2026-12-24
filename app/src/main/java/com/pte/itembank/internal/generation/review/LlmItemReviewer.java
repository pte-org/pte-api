package com.pte.itembank.internal.generation.review;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.draft.AnswerHint;
import com.pte.itembank.internal.generation.draft.ItemDraft;
import com.pte.itembank.internal.generation.exception.GenerationRequestInvalidException;
import com.pte.itembank.internal.generation.llm.LlmGateway;
import com.pte.itembank.internal.generation.llm.LlmRole;
import com.pte.itembank.internal.generation.pipeline.GeneratedItem;
import com.pte.itembank.internal.generation.pipeline.GenerationCallBudget;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reviews a generated draft using the Reviewer role. Temperature is set to 0 for consistency.
 * Context is independent: includes task spec, rubric traits, and CEFR descriptions,
 * but NOT the generator's prompt or reasoning.
 */
@Component
public class LlmItemReviewer {

    private final LlmGateway llmGateway;
    private final ReviewPromptBuilder promptBuilder;
    private final ReviewVerdictParser verdictParser;

    public LlmItemReviewer(LlmGateway llmGateway, ReviewPromptBuilder promptBuilder,
                          ReviewVerdictParser verdictParser) {
        this.llmGateway = llmGateway;
        this.promptBuilder = promptBuilder;
        this.verdictParser = verdictParser;
    }

    /** The names the editor gave the reviewer's criteria, by key: what a failure is explained with. */
    public java.util.Map<String, String> criterionNames() {
        return promptBuilder.checklistNames();
    }

    /**
     * Reviews the draft and returns a verdict. The budget is consumed for this single call.
     * If a fix suggestion is provided (from a previous failed attempt), it is included in the prompt.
     */
    public ReviewVerdict review(ItemDraft draft, String taskTypeKey, CefrLevel cefrLevel,
                               GenerationCallBudget budget, String fixSuggestion) {
        return review(draft, null, taskTypeKey, cefrLevel, budget, fixSuggestion);
    }

    /** Reviews a generated item together with its answer hints, which must not give the answer away. */
    public ReviewVerdict review(GeneratedItem item, String taskTypeKey, CefrLevel cefrLevel,
                               GenerationCallBudget budget, String fixSuggestion) {
        return review(item.draft(), AnswerHint.of(item.question()), taskTypeKey, cefrLevel, budget, fixSuggestion);
    }

    private ReviewVerdict review(ItemDraft draft, AnswerHint hint, String taskTypeKey, CefrLevel cefrLevel,
                                 GenerationCallBudget budget, String fixSuggestion) {
        List<String> checklist = promptBuilder.checklistKeys();
        if (checklist.isEmpty()) {
            // An editor removed every criterion: there is nothing to review against, so the question is kept as written.
            ReviewChecks.notReviewed(taskTypeKey, cefrLevel);
            return ReviewVerdict.notReviewed();
        }
        budget.consume(); // One review call

        // A picture is written from its own prompt, so its requirements are the ones to check.
        String promptKey = draft instanceof ItemDraft.PictureDraft
                ? QuestionGenerationConstants.PROMPT_KEY_DESCRIBE_IMAGE_PICTURE : taskTypeKey;
        String systemPrompt = promptBuilder.buildSystemPrompt(taskTypeKey, promptKey);
        // Each line of the task prompt's requirements is answered as a check of its own.
        Map<String, String> requirements = promptBuilder.requirements(promptKey);
        String userPrompt = promptBuilder.buildUserPrompt(draft, hint, cefrLevel, fixSuggestion)
                + ReviewRequirements.block(requirements);

        ReviewChecks.prompt(taskTypeKey, cefrLevel, systemPrompt, userPrompt, hint != null,
                fixSuggestion != null && !fixSuggestion.isBlank(), checklist, requirements,
                promptBuilder.reviewerIntro());

        ReviewChecks.reviewing();
        String jsonResponse = llmGateway.completeJson(LlmRole.REVIEWER, systemPrompt, userPrompt);
        ReviewChecks.reviewed(jsonResponse);
        List<String> expected = new ArrayList<>(checklist);
        expected.addAll(requirements.keySet());
        ReviewVerdict verdict;
        try {
            verdict = verdictParser.parse(jsonResponse, cefrLevel, expected).withRequirements(requirements);
        } catch (GenerationRequestInvalidException unreadable) {
            ReviewChecks.unreadable();
            throw unreadable;
        }
        ReviewChecks.verdict(verdict);
        return verdict;
    }
}
