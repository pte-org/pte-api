package com.pte.reporting.internal.formula.version;

import com.pte.reporting.FormulaResult;
import com.pte.reporting.FormulaTerm;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.SkillFormulaProvider;
import com.pte.reporting.internal.formula.FormulaBlock;
import com.pte.reporting.internal.formula.FormulaCompiler;
import com.pte.reporting.internal.formula.dto.FormulaEvaluateRequest;
import com.pte.reporting.internal.formula.dto.FormulaEvaluateResponse;
import com.pte.reporting.internal.formula.dto.FormulaPreviewResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.pte.reporting.internal.formula.version.SkillFormulaResponseMapper.max;
import static com.pte.reporting.internal.formula.version.SkillFormulaResponseMapper.min;

/** Trying formulas and scores out. Nothing here is stored. */
@Service
public class SkillFormulaCalculationService {

    private final SkillFormulaProvider formulas;

    public SkillFormulaCalculationService(SkillFormulaProvider formulas) {
        this.formulas = formulas;
    }

    public FormulaPreviewResponse preview(List<FormulaBlock> blocks, ScoreRounding rounding) {
        FormulaCompiler.Compilation compilation = FormulaCompiler.compile(blocks, rounding);
        if (!compilation.valid()) {
            return new FormulaPreviewResponse(false, compilation.errors(), null, null, null);
        }
        SkillFormula formula = compilation.formula();
        ScoreRange scale = SkillFormulaResponseMapper.nominalScale(formula);
        return new FormulaPreviewResponse(true, List.of(), formula.expression(), min(scale), max(scale));
    }

    /** Scores four skills and Overall with the ACTIVE formula, choosing task types as a report does. */
    public FormulaEvaluateResponse evaluate(FormulaEvaluateRequest request) {
        SkillFormula formula = formulas.active();
        List<FormulaEvaluateResponse.Skill> skills = new ArrayList<>();
        List<FormulaResult> results = new ArrayList<>();
        List<List<BigDecimal>> weights = new ArrayList<>();
        for (FormulaEvaluateRequest.Skill skill : request.skills()) {
            List<FormulaTerm> terms = skill.terms().stream()
                    .filter(term -> term.weight().signum() > 0)
                    .map(term -> new FormulaTerm(term.taskType(), term.weight(), term.average()))
                    .toList();
            List<BigDecimal> skillWeights = terms.stream().map(FormulaTerm::weight).toList();
            FormulaResult result = formula.evaluate(terms);
            ScoreRange scale = formula.displayRange(List.of(skillWeights)).orElse(null);
            skills.add(new FormulaEvaluateResponse.Skill(skill.skill(), result.score(), min(scale), max(scale),
                    result.sums()));
            results.add(result);
            weights.add(skillWeights);
        }
        ScoreRange scale = formula.displayRange(weights).orElse(null);
        return new FormulaEvaluateResponse(formula.expression(), formula.rounding(), skills,
                new FormulaEvaluateResponse.Overall(formula.overall(results).score(), min(scale), max(scale)));
    }
}
