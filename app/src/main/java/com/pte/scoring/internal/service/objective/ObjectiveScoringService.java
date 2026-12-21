package com.pte.scoring.internal.service.objective;

import com.pte.itembank.TaskRuntimeProfileDescriptor;
import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.domain.enums.ScoringMethod;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.exception.UnsupportedTaskTypeException;
import com.pte.scoring.internal.rubric.objective.ObjectivePolicyResolver;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * Rule-based scoring for objective task types: the 5 PTE Reading types plus
 * the four option-based Listening types ({@code MC_LISTENING_SINGLE}, {@code
 * MC_LISTENING_MULTIPLE}, {@code HIGHLIGHT_CORRECT_SUMMARY}, and {@code
 * SELECT_MISSING_WORD}), plus the reference-based {@code
 * FILL_IN_THE_BLANKS_TYPE_IN}, {@code HIGHLIGHT_INCORRECT_WORDS}, and {@code
 * WRITE_FROM_DICTATION} types. Since Phase 4 (plans/score-template-exam-generation),
 * WHICH task types these are is the exam item's decision
 * (via the runtime contract frozen on the exam item) — {@link #supports} is a trivial gate
 * on the already-resolved {@link ScoringMethod}, not a second hardcoded set;
 * {@link #score}'s per-task-type algorithm switch is unchanged.
 */
@Service
public class ObjectiveScoringService {

    private final OptionAnswerScorer optionScorer;
    private final ReferenceAnswerScorer referenceScorer;
    private final ObjectivePolicyResolver policies;

    @Autowired
    public ObjectiveScoringService(JsonMapper jsonMapper, ObjectivePolicyResolver policies) {
        this.optionScorer = new OptionAnswerScorer(jsonMapper);
        this.referenceScorer = new ReferenceAnswerScorer(jsonMapper);
        this.policies = policies;
    }

    /** Without a resolver every answer is scored with the default policy (tests of the rules themselves). */
    public ObjectiveScoringService(JsonMapper jsonMapper) {
        this(jsonMapper, null);
    }

    /** The rubric version an exam answer is scored with; callers read it once per session. */
    public UUID examPin(UUID sessionPublicId, UUID examDefinitionPublicId) {
        return policies == null ? null : policies.examPin(sessionPublicId, examDefinitionPublicId);
    }

    /** Scores with the policy of {@code rubricVersionPublicId} (null: the ACTIVE version). */
    public int scoreWithVersion(SubmittedAnswerView answer, UUID rubricVersionPublicId) {
        ObjectiveRulePolicy policy = policies == null ? ObjectiveRulePolicy.DEFAULT
                : policies.forVersion(rubricVersionPublicId, answer.taskType());
        return score(answer, policy);
    }

    public boolean supports(ScoringMethod scoringMethod) {
        return scoringMethod == ScoringMethod.OBJECTIVE;
    }

    /**
     * @return raw score on a 0–100 PERCENTAGE scale (100 correct, 0 incorrect)
     * — NOT 0/1. AI scoring (also 0–100) must combine with objective scores in
     * reporting's aggregation formula (percentCorrect = average of
     * contributing rawScores / 100), so every scorer must share one scale.
     * {@code policy} is the rubric version's choice for the task type (the catalog default when none is pinned).
     */
    public int score(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        TaskRuntimeProfileDescriptor runtime = answer.runtime();
        String route = runtime == null ? answer.taskType() : runtime.rendererKey();
        return switch (route) {
            case ScoringConstants.TASK_TYPE_MC_READING_SINGLE, ScoringConstants.TASK_TYPE_MC_LISTENING_SINGLE,
                    ScoringConstants.TASK_TYPE_HIGHLIGHT_CORRECT_SUMMARY,
                    ScoringConstants.TASK_TYPE_SELECT_MISSING_WORD, "MC_READING_SINGLE_V1", "MC_LISTENING_SINGLE_V1",
                    "HIGHLIGHT_CORRECT_SUMMARY_V1", "SELECT_MISSING_WORD_V1" -> optionScorer.scoreSingleChoice(answer, policy);
            case ScoringConstants.TASK_TYPE_MC_READING_MULTIPLE, ScoringConstants.TASK_TYPE_MC_LISTENING_MULTIPLE,
                    "MC_READING_MULTIPLE_V1", "MC_LISTENING_MULTIPLE_V1" ->
                    optionScorer.scoreMultipleChoice(answer, policy);
            case ScoringConstants.TASK_TYPE_RE_ORDER_PARAGRAPHS, "RE_ORDER_PARAGRAPHS_V1" ->
                    optionScorer.scoreReorderParagraphs(answer, policy);
            case ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_DRAG_AND_DROP,
                    ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_DROPDOWN, "FILL_IN_THE_BLANKS_DRAG_AND_DROP_V1",
                    "FILL_IN_THE_BLANKS_DROPDOWN_V1" -> optionScorer.scoreFillBlanks(answer, policy);
            case ScoringConstants.TASK_TYPE_FILL_IN_THE_BLANKS_TYPE_IN, "FILL_IN_THE_BLANKS_TYPE_IN_V1" ->
                    referenceScorer.scoreListeningFillBlanks(answer, policy);
            case ScoringConstants.TASK_TYPE_HIGHLIGHT_INCORRECT_WORDS, "HIGHLIGHT_INCORRECT_WORDS_V1" ->
                    referenceScorer.scoreHighlightIncorrectWords(answer, policy);
            case ScoringConstants.TASK_TYPE_WRITE_FROM_DICTATION, "WRITE_FROM_DICTATION_V1" ->
                    referenceScorer.scoreWriteFromDictation(answer, policy);
            default -> throw new UnsupportedTaskTypeException();
        };
    }
}
