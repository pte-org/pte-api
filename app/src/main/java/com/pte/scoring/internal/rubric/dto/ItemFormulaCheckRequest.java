package com.pte.scoring.internal.rubric.dto;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.shared.formula.FormulaBlock;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * A formula to check. {@code taskParameters} is the task type's entry of the version being written, so the maxima and
 * gates tried are the ones it will be scored with; {@code blocks} null checks the default formula. {@code sample} is
 * one set of trait points to work the score out for, so the formula can be tried before it is saved.
 */
public record ItemFormulaCheckRequest(
        @NotBlank @Size(max = RubricConstants.MAX_TASK_TYPE_LENGTH) String taskType,
        List<FormulaBlock> blocks,
        @NotNull JsonNode taskParameters,
        Sample sample) {

    public ItemFormulaCheckRequest(String taskType, List<FormulaBlock> blocks, JsonNode taskParameters) {
        this(taskType, blocks, taskParameters, null);
    }

    /** {@code wordCount} is the maximum of a trait scored per word; null for the other task types. */
    public record Sample(Map<String, Integer> traitScores, Integer wordCount) {
    }
}
