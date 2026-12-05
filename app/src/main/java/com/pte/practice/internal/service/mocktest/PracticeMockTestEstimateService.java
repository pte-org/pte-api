package com.pte.practice.internal.service.mocktest;

import com.pte.assessment.ExamDefinitionService;
import com.pte.assessment.dto.response.ExamDefinitionResponse;
import com.pte.practice.internal.domain.PracticeMockTest;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.repository.PracticeMockTestRepository;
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
 * Estimated overall scores (10-90) of many mock test sessions at once, for the history list. Same rule as the review:
 * only a completed mock test has one, and it uses the template its test was built from (or the active one).
 */
@Service
public class PracticeMockTestEstimateService {

    private final PracticeMockTestRepository mockTestRepository;
    private final ExamDefinitionService scoreTemplateService;
    private final PracticeMockTestService mockTestService;

    public PracticeMockTestEstimateService(PracticeMockTestRepository mockTestRepository,
            ExamDefinitionService scoreTemplateService, PracticeMockTestService mockTestService) {
        this.mockTestRepository = mockTestRepository;
        this.scoreTemplateService = scoreTemplateService;
        this.mockTestService = mockTestService;
    }

    /** Overall estimate by session id; a session without one is absent. */
    @Transactional(readOnly = true)
    public Map<Long, Integer> overallBySessionId(Collection<PracticeSession> sessions,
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
        Map<Long, Integer> overalls = new HashMap<>();
        for (PracticeSession session : finished) {
            ExamDefinitionResponse template = templates.get(session.getMockTestId());
            if (template == null) {
                continue;
            }
            Integer overall = mockTestService.estimateFor(
                    itemsBySessionId.getOrDefault(session.getId(), List.of()), template).overall();
            if (overall != null) {
                overalls.put(session.getId(), overall);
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
