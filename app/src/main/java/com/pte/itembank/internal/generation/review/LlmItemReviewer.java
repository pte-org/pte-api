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
    private final PromptTraceSource traces;

    public LlmItemReviewer(LlmGateway llmGateway, ReviewPromptBuilder promptBuilder,
                          ReviewVerdictParser verdictParser, PromptTraceSource traces) {
        this.llmGateway = llmGateway;
        this.promptBuilder = promptBuilder;
        this.verdictParser = verdictParser;
        this.traces = traces;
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
        budget.consume(); // One review call

        // A picture is written from its own prompt, so its requirements are the ones to check.
        String promptKey = draft instanceof ItemDraft.PictureDraft
                ? QuestionGenerationConstants.PROMPT_KEY_DESCRIBE_IMAGE_PICTURE : taskTypeKey;
        String systemPrompt = promptBuilder.buildSystemPrompt(taskTypeKey, promptKey);
        // Lines just added to the prompts are judged in the same call, as advisory evidence that the change took effect.
        PromptTrace trace = traces.trace(promptKey);
        String userPrompt = promptBuilder.buildUserPrompt(draft, hint, cefrLevel, fixSuggestion)
                + PromptTraceReview.block(trace);

        ReviewChecks.prompt(taskTypeKey, cefrLevel, systemPrompt, userPrompt, hint != null,
                fixSuggestion != null && !fixSuggestion.isBlank(), promptBuilder.checklistKeys(), trace);

        ReviewChecks.reviewing();
        String jsonResponse = llmGateway.completeJson(LlmRole.REVIEWER, systemPrompt, userPrompt);
        ReviewChecks.reviewed(jsonResponse);
        ReviewVerdict verdict;
        try {
            verdict = verdictParser.parse(jsonResponse, cefrLevel);
        } catch (GenerationRequestInvalidException unreadable) {
            ReviewChecks.unreadable();
            throw unreadable;
        }
        ReviewChecks.verdict(verdict);
        return verdict.withTrace(PromptTraceReview.assess(trace, jsonResponse, verdict));
    }
}
