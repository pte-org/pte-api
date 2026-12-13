package com.pte.reporting.internal.formula.dto;

import com.pte.reporting.internal.formula.FormulaConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Weights and task-type averages of the four skills, to score with the ACTIVE formula. */
public record FormulaEvaluateRequest(
        @NotNull @Size(min = FormulaConstants.SKILL_COUNT, max = FormulaConstants.SKILL_COUNT)
        List<@NotNull @Valid Skill> skills) {

    public record Skill(
            @NotBlank @Size(max = FormulaConstants.MAX_SKILL_NAME_LENGTH) String skill,
            @NotNull @Size(max = FormulaConstants.MAX_TERMS_PER_SKILL) List<@NotNull @Valid Term> terms) {
    }

    /** A task type without an average is simply left out; one with weight 0 is ignored. */
    public record Term(
            @NotBlank @Size(max = FormulaConstants.MAX_TASK_TYPE_LENGTH) String taskType,
            @NotNull @DecimalMin(FormulaConstants.TERM_MIN) @DecimalMax(FormulaConstants.TERM_MAX)
            @Digits(integer = FormulaConstants.TERM_INTEGER_DIGITS, fraction = FormulaConstants.TERM_DECIMALS)
            BigDecimal weight,
            @NotNull @DecimalMin(FormulaConstants.TERM_MIN) @DecimalMax(FormulaConstants.TERM_MAX)
            @Digits(integer = FormulaConstants.TERM_INTEGER_DIGITS, fraction = FormulaConstants.TERM_DECIMALS)
            BigDecimal average) {
    }
}
