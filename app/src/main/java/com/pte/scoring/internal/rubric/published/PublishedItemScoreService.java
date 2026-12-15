package com.pte.scoring.internal.rubric.published;

import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.LevelRules;
import com.pte.scoring.rubric.RubricScorer;
import com.pte.scoring.rubric.ScoreTrace;
import com.pte.scoring.rubric.TraitDefinition;
import com.pte.scoring.rubric.TraitScoreSet;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * The ACTIVE rubric as the public "About PTE" page shows it. Read only, no sign-in, and no attempt data: the page
 * sends made-up points and gets back what the scorer makes of them.
 */
@Service
public class PublishedItemScoreService {

    private final ScoringRubricVersionRepository versions;
    private final RubricResolver resolver;

    public PublishedItemScoreService(ScoringRubricVersionRepository versions, RubricResolver resolver) {
        this.versions = versions;
        this.resolver = resolver;
    }

    @Transactional(readOnly = true)
    public List<PublishedItemRule> rules() {
        return resolver.effectiveRubrics(active()).values().stream()
                .filter(rubric -> !rubric.task().isObjective())
                .map(PublishedItemScoreService::rule)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublishedItemScore> score(PublishedItemScoreRequest request) {
        Map<String, EffectiveRubric> rubrics = resolver.effectiveRubrics(active());
        return request.items().stream().map(item -> {
            EffectiveRubric rubric = rubrics.get(item.taskType());
            if (rubric == null) {
                throw new RubricVersionException(HttpStatus.NOT_FOUND, RubricConstants.RUBRIC_TASK_TYPE_UNKNOWN);
            }
            ScoreTrace trace = RubricScorer.score(rubric, new TraitScoreSet(item.traitScores(), item.wordCount()));
            return new PublishedItemScore(item.taskType(), trace.itemScore(), trace.gateTriggeredBy());
        }).toList();
    }

    private ScoringRubricVersion active() {
        return versions.findByStatus(RubricVersionStatus.ACTIVE)
                .orElseThrow(() -> new RubricVersionException(HttpStatus.NOT_FOUND,
                        RubricConstants.RUBRIC_VERSION_NO_ACTIVE));
    }

    private static PublishedItemRule rule(EffectiveRubric rubric) {
        List<PublishedItemRule.Trait> traits = rubric.task().traits().stream()
                .map(trait -> new PublishedItemRule.Trait(trait.key(), maximum(rubric, trait),
                        rubric.isGateEnabled(trait.key())))
                .toList();
        return new PublishedItemRule(rubric.task().taskType(), traits, rubric.parameters().itemFormula(),
                rubric.parameters().itemRounding());
    }

    private static Integer maximum(EffectiveRubric rubric, TraitDefinition trait) {
        return LevelRules.scaleOf(rubric.task(), rubric.parameters(), trait).isPerWord()
                ? null : rubric.maxOf(trait, null);
    }
}
