package com.pte.scoring.internal.rubric.formula;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckRequest;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckResponse;
import com.pte.scoring.internal.rubric.dto.ItemFormulaCheckResponse.SampleScore;
import com.pte.scoring.internal.rubric.service.RubricParametersCodec;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.RubricScoreException;
import com.pte.scoring.rubric.RubricScorer;
import com.pte.scoring.rubric.ScoreTrace;
import com.pte.scoring.rubric.TaskRubric;
import com.pte.scoring.rubric.TraitScoreSet;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Checks a formula while it is being written, against the task type's parameters as the editor has them. */
@Service
public class ItemFormulaCheckService {

    private final RubricCatalog catalog;
    private final RubricParametersCodec codec;

    public ItemFormulaCheckService(RubricCatalog catalog, RubricParametersCodec codec) {
        this.catalog = catalog;
        this.codec = codec;
    }

    public ItemFormulaCheckResponse check(ItemFormulaCheckRequest request) {
        TaskRubric task = catalog.find(request.taskType()).orElseThrow(() -> new RubricVersionException(
                HttpStatus.NOT_FOUND, RubricConstants.RUBRIC_TASK_TYPE_UNKNOWN));
        if (task.isObjective()) {
            throw new RubricVersionException(HttpStatus.BAD_REQUEST, RubricConstants.ITEM_FORMULA_NOT_ALLOWED);
        }
        RubricParameters parameters = codec.decodeTaskParameters(request.taskParameters());
        ItemFormulaCheckResponse result = ItemFormulaCheck.check(task, parameters, request.blocks());
        if (request.sample() == null || !result.errors().isEmpty()) {
            return result;
        }
        return result.withSample(sampleScore(task,
                parameters.withItemFormula(request.blocks(), parameters.itemRounding()), request.sample()));
    }

    /** Worked out by the scorer itself; null for points this task type cannot have. */
    private static SampleScore sampleScore(TaskRubric task, RubricParameters parameters,
                                           ItemFormulaCheckRequest.Sample sample) {
        if (sample.traitScores() == null) {
            return null;
        }
        try {
            ScoreTrace trace = RubricScorer.score(new EffectiveRubric(task, parameters),
                    new TraitScoreSet(sample.traitScores(), sample.wordCount()));
            return new SampleScore(trace.itemScore(), trace.gateTriggeredBy());
        } catch (RubricScoreException exception) {
            return null;
        }
    }
}
