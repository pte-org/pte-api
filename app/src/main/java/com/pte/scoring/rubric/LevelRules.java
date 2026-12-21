package com.pte.scoring.rubric;

import com.pte.scoring.internal.constant.ScoringConstants;

import java.util.List;

/**
 * Which traits a rubric version may give another number of levels, what their thresholds mean, and the scale that
 * follows from the version. One rule for the validator, the resolver and {@link EffectiveRubric}:
 * <ul>
 *   <li>an AI-scored trait: its levels are what the model chooses from, so the count follows its level texts;</li>
 *   <li>an Azure trait (Pronunciation, Oral Fluency): one minimum Azure score (0-100) per level above 0;</li>
 *   <li>Repeat Sentence Content: one minimum share of words in sequence (%) per level above 0;</li>
 *   <li>Form: its levels are the Form scores its word bands may give, so the count follows its level texts;</li>
 *   <li>every other trait (per word, right/wrong) keeps the catalog scale; only its texts may change.</li>
 * </ul>
 */
public final class LevelRules {

    /** What a trait's thresholds compare. */
    public enum ThresholdKind { NONE, AZURE_SCORE, SEQUENCE_PERCENT }

    private LevelRules() {
    }

    public static ThresholdKind thresholdKind(TaskRubric task, TraitDefinition trait) {
        if (trait.source() == TraitSource.AZURE) {
            return ThresholdKind.AZURE_SCORE;
        }
        boolean sequenceContent = ScoringConstants.TASK_TYPE_REPEAT_SENTENCE.equals(task.taskType())
                && RubricTraits.CONTENT.equals(trait.key()) && trait.source() == TraitSource.MECHANICAL;
        return sequenceContent ? ThresholdKind.SEQUENCE_PERCENT : ThresholdKind.NONE;
    }

    /** Whether a version may give the trait another number of levels. */
    public static boolean countEditable(TaskRubric task, TraitDefinition trait) {
        return !trait.scale().isPerWord()
                && (trait.source() == TraitSource.AI_LLM || thresholdKind(task, trait) != ThresholdKind.NONE
                || isFormWithBands(task, trait));
    }

    private static boolean isFormWithBands(TaskRubric task, TraitDefinition trait) {
        return task.formRule() != null && RubricTraits.FORM.equals(trait.key());
    }

    /**
     * The trait's scale in this version: set by its thresholds when it has them, by its level texts when it is
     * AI-scored or Form, else the catalog's. Untouched parameters always give the catalog scale.
     */
    public static TraitScale scaleOf(TaskRubric task, RubricParameters parameters, TraitDefinition trait) {
        if (!countEditable(task, trait)) {
            return trait.scale();
        }
        List<Integer> thresholds = parameters.levelThresholds().get(trait.key());
        if (thresholdKind(task, trait) != ThresholdKind.NONE) {
            return thresholds == null ? trait.scale() : TraitScale.fixed(thresholds.size());
        }
        List<String> texts = parameters.levelTexts().get(trait.key());
        return texts == null ? trait.scale() : TraitScale.fixed(texts.size() - 1);
    }
}
