package com.pte.itembank.internal.generation.review;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.internal.generation.draft.ItemDraft;
import com.pte.itembank.internal.generation.llm.LlmGateway;
import com.pte.itembank.internal.generation.llm.LlmRole;
import com.pte.itembank.internal.generation.pipeline.GenerationCallBudget;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LlmItemReviewerTest {

    private static final String TASK = "ANSWER_SHORT_QUESTION";

    private final LlmGateway llm = mock(LlmGateway.class);
    private final ReviewPromptBuilder prompts = mock(ReviewPromptBuilder.class);
    private final LlmItemReviewer reviewer = new LlmItemReviewer(llm, prompts, new ReviewVerdictParser());

    private static ItemDraft draft() {
        return new ItemDraft.ListeningDraft("animals", "Dolphins use sound to find food.",
                "What do dolphins use to find food?", List.of(), List.of(), List.of(), "sound");
    }

    @Test
    void withNoCriterionLeftTheQuestionPassesWithoutCallingTheReviewer() {
        when(prompts.checklistKeys()).thenReturn(List.of());
        GenerationCallBudget budget = new GenerationCallBudget(3);

        ReviewVerdict verdict = reviewer.review(draft(), TASK, CefrLevel.B1, budget, null);

        assertThat(verdict.isPassed()).isTrue();
        assertThat(verdict.skipped()).isTrue();
        assertThat(verdict.checks()).isEmpty();
        assertThat(budget.remaining()).isEqualTo(3);
        verifyNoInteractions(llm);
    }

    @Test
    void eachRequirementIsAskedForAndABrokenOneFailsTheQuestion() {
        when(prompts.checklistKeys()).thenReturn(List.of("clarity"));
        when(prompts.buildSystemPrompt(TASK, TASK)).thenReturn("system");
        when(prompts.buildUserPrompt(any(ItemDraft.class), any(), eq(CefrLevel.B1), any())).thenReturn("user");
        when(prompts.requirements(TASK)).thenReturn(Map.of("req-1", "The question must be about animals."));
        when(llm.completeJson(eq(LlmRole.REVIEWER), anyString(), anyString())).thenReturn("""
                {"verdict": "PASS", "checks": {"clarity": {"ok": true, "note": "Clear"},
                 "req-1": {"ok": false, "note": "Not about animals"}}, "fixSuggestion": "Use an animal"}
                """);

        ReviewVerdict verdict = reviewer.review(draft(), TASK, CefrLevel.B1, new GenerationCallBudget(3), null);

        verify(llm).completeJson(eq(LlmRole.REVIEWER), eq("system"),
                contains("req-1: The question must be about animals."));
        assertThat(verdict.isPassed()).isFalse();
        assertThat(verdict.requirements()).containsEntry("req-1", "The question must be about animals.");
        assertThat(verdict.checks()).containsKeys("clarity", "req-1");
    }
}
