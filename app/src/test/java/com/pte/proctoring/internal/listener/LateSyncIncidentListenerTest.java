package com.pte.proctoring.internal.listener;

import com.pte.attempt.dto.event.AttemptLateSyncRejectedEvent;
import com.pte.proctoring.domain.ExamIncident;
import com.pte.proctoring.domain.enums.IncidentOrigin;
import com.pte.proctoring.internal.repository.ExamIncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-01 (decision H1): a late save the server refused leaves one {@code LATE_SYNC_REJECTED} incident per attempt so
 * the Host/Proctor can follow up. The incident is REPORTED (so it shows in the incident list with the NEW handling
 * workflow), and "once per attempt" is the fixed client event id {@code LATE_SYNC_REJECTED}, looked up with the
 * existing {@code findByAttemptPublicIdAndClientEventId} (the DB unique key on attempt + client event stays the net).
 * The listener must run in its own transaction (the rejected save's transaction rolls back).
 */
@ExtendWith(MockitoExtension.class)
class LateSyncIncidentListenerTest {

    private final UUID attemptId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final Instant rejectedAt = Instant.parse("2026-11-28T10:05:00Z");

    @Mock
    private ExamIncidentRepository incidents;

    private LateSyncIncidentListener listener;

    @BeforeEach
    void setUp() {
        listener = new LateSyncIncidentListener(incidents);
    }

    private AttemptLateSyncRejectedEvent event() {
        return new AttemptLateSyncRejectedEvent(attemptId, sessionId, tenantId, studentId, rejectedAt);
    }

    @Test
    void theFirstRejectedSaveOfAnAttemptRecordsTheIncident() {
        when(incidents.findByAttemptPublicIdAndClientEventId(attemptId, "LATE_SYNC_REJECTED"))
                .thenReturn(Optional.empty());

        listener.onLateSyncRejected(event());

        ArgumentCaptor<ExamIncident> saved = ArgumentCaptor.forClass(ExamIncident.class);
        verify(incidents).save(saved.capture());
        ExamIncident incident = saved.getValue();
        assertThat(incident.getType()).isEqualTo("LATE_SYNC_REJECTED");
        assertThat(incident.getOrigin()).isEqualTo(IncidentOrigin.REPORTED);
        assertThat(incident.getStatus()).isEqualTo("NEW");
        assertThat(incident.getSeverity()).isEqualTo("WARNING");
        assertThat(incident.getClientEventId()).isEqualTo("LATE_SYNC_REJECTED");
        assertThat(incident.getTitle()).isNotBlank();
        assertThat(incident.getTenantId()).isEqualTo(tenantId);
        assertThat(incident.getSessionPublicId()).isEqualTo(sessionId);
        assertThat(incident.getStudentPublicId()).isEqualTo(studentId);
        assertThat(incident.getAttemptPublicId()).isEqualTo(attemptId);
        assertThat(incident.getDetectedAt()).isEqualTo(rejectedAt);
    }

    @Test
    void aSecondRejectedSaveOfTheSameAttemptRecordsNothingMore() {
        when(incidents.findByAttemptPublicIdAndClientEventId(attemptId, "LATE_SYNC_REJECTED"))
                .thenReturn(Optional.of(new ExamIncident()));

        listener.onLateSyncRejected(event());

        verify(incidents, never()).save(any());
    }
}
