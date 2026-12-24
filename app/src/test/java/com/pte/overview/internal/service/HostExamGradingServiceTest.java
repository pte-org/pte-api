package com.pte.overview.internal.service;

import com.pte.overview.internal.dto.response.grading.ExamGradingStage;
import com.pte.overview.internal.dto.response.grading.ExamGradingStatusResponse;
import com.pte.reporting.ReportingOverviewService;
import com.pte.scoring.ScoringOverviewService;
import com.pte.scoring.ScoringOverviewService.SessionBacklog;
import com.pte.session.SessionService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HostExamGradingServiceTest {

    private static final UUID TENANT = UUID.randomUUID();

    private final ScoringOverviewService scoring = mock(ScoringOverviewService.class);
    private final ReportingOverviewService reporting = mock(ReportingOverviewService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final HostExamGradingService service = new HostExamGradingService(scoring, reporting, sessions);

    @Test
    void eachExamGetsTheMostUrgentStageItIsIn() {
        UUID failed = UUID.randomUUID();
        UUID scoringOnly = UUID.randomUUID();
        UUID frozen = UUID.randomUUID();
        UUID unpublished = UUID.randomUUID();
        when(scoring.backlogBySession(TENANT)).thenReturn(Map.of(
                failed, new SessionBacklog(4, 2),
                scoringOnly, new SessionBacklog(7, 0)));
        when(sessions.frozenGradingSessionIds(TENANT)).thenReturn(List.of(failed, frozen));
        when(reporting.awaitingPublicationBySession(TENANT)).thenReturn(Map.of(frozen, 3L, unpublished, 5L));

        Map<UUID, ExamGradingStatusResponse> byExam = service.statuses(TENANT).stream()
                .collect(java.util.stream.Collectors.toMap(ExamGradingStatusResponse::sessionPublicId, s -> s));

        assertThat(byExam).hasSize(4);
        assertThat(byExam.get(failed).stage()).isEqualTo(ExamGradingStage.FAILED);
        assertThat(byExam.get(failed).failedAnswers()).isEqualTo(2);
        assertThat(byExam.get(failed).scoringAnswers()).isEqualTo(4);
        // Failed answers decide its stage, but it is still waiting for finalisation too.
        assertThat(byExam.get(failed).awaitingFinalisation()).isTrue();
        assertThat(byExam.get(scoringOnly).awaitingFinalisation()).isFalse();
        assertThat(byExam.get(scoringOnly).stage()).isEqualTo(ExamGradingStage.SCORING);
        assertThat(byExam.get(frozen).stage()).isEqualTo(ExamGradingStage.AWAITING_FINALISATION);
        assertThat(byExam.get(unpublished).stage()).isEqualTo(ExamGradingStage.AWAITING_PUBLICATION);
        assertThat(byExam.get(unpublished).unpublishedResults()).isEqualTo(5);
    }

    @Test
    void anExamWithNothingOutstandingIsNotListed() {
        UUID done = UUID.randomUUID();
        when(scoring.backlogBySession(TENANT)).thenReturn(Map.of(done, new SessionBacklog(0, 0)));
        when(sessions.frozenGradingSessionIds(TENANT)).thenReturn(List.of());
        when(reporting.awaitingPublicationBySession(TENANT)).thenReturn(Map.of(done, 0L));

        assertThat(service.statuses(TENANT)).isEmpty();
    }
}
