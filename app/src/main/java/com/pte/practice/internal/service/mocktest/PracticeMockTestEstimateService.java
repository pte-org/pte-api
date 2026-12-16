package com.pte.practice.internal.service.mocktest;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.practice.internal.domain.PracticeMockTest;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.repository.PracticeMockTestRepository;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Estimated overall scores of many mock test sessions at once, for the history list. Same rule as the review:
 * only a completed mock test has one, and it uses the template its test was built from (or the active one) and the
 * skill formula pinned when the session completed (or the active one).
 */
@Service
public class PracticeMockTestEstimateService {

    private final PracticeMockTestRepository mockTestRepository;
    private final ExamDefinitionService scoreTemplateService;
    private final PracticeScoreEstimator estimator;

    public PracticeMockTestEstimateService(PracticeMockTestRepository mockTestRepository,
            ExamDefinitionService scoreTemplateService, PracticeScoreEstimator estimator) {
        this.mockTestRepository = mockTestRepository;
        this.scoreTemplateService = scoreTemplateService;
        this.estimator = estimator;
    }

    /** An overall estimate and the range it is on. */
    public record Estimate(Integer overall, ScoreRange scale) {
    }

    /** Overall estimate by session id; a session without one is absent. */
    @Transactional(readOnly = true)
    public Map<Long, Estimate> overallBySessionId(Collection<PracticeSession> sessions,
            Map<Long, List<PracticeResponse>> itemsBySessionId) {
        List<PracticeSession> finished = sessions.stream()
                .filter(session -> session.effectiveKind() == PracticeSessionKind.MOCK_TEST
                        && session.getStatus() == PracticeSessionStatus.COMPLETED && session.getMockTestId() != null)
                .toList();
        if (finished.isEmpty()) {
            return Map.of();
        }
        Map<Long, ExamDefinitionResponse> templates = templatesByMockTestId(
                finished.stream().map(PracticeSession::getMockTestId).collect(Collectors.toSet()));
        // Each session keeps the formula pinned when it completed (null key: the active one); read each version once.
        Map<UUID, SkillFormula> formulas = new HashMap<>();
        Map<Long, Estimate> overalls = new HashMap<>();
        Map<String, ScoreRange> scales = new HashMap<>();
        for (PracticeSession session : finished) {
            ExamDefinitionResponse template = templates.get(session.getMockTestId());
            if (template == null) {
                continue;
            }
            UUID pinned = session.getSkillFormulaPublicId();
            SkillFormula formula = formulas.get(pinned);
            if (formula == null) {
                formula = estimator.formulaFor(pinned);
                formulas.put(pinned, formula);
            }
            SkillFormula used = formula;
            Integer overall = estimator.overall(used,
                    itemsBySessionId.getOrDefault(session.getId(), List.of()).stream()
                            .map(PracticeScoreEstimator::toScoredItem).toList(), template.items());
            if (overall != null) {
                ScoreRange scale = scales.computeIfAbsent(template.publicId() + "|" + pinned,
                        id -> estimator.overallScale(used, template.items()));
                overalls.put(session.getId(), new Estimate(overall, scale));
            }
        }
        return overalls;
    }

    private Map<Long, ExamDefinitionResponse> templatesByMockTestId(Collection<Long> mockTestIds) {
        List<PracticeMockTest> tests = mockTestRepository.findAllById(mockTestIds);
        Map<UUID, ExamDefinitionResponse> pinned = scoreTemplateService.getByPublicIds(tests.stream()
                .map(PracticeMockTest::getTemplatePublicId).filter(Objects::nonNull).collect(Collectors.toSet()));
        ExamDefinitionResponse active = tests.stream().allMatch(test -> test.getTemplatePublicId() != null)
                ? null : scoreTemplateService.findActive().orElse(null);
        Map<Long, ExamDefinitionResponse> templates = new HashMap<>();
        for (PracticeMockTest test : tests) {
            templates.put(test.getId(),
                    test.getTemplatePublicId() == null ? active : pinned.get(test.getTemplatePublicId()));
        }
        return templates;
    }
}
