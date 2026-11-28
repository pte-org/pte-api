package com.pte.proctoring.internal.listener;

import com.pte.attempt.dto.event.AttemptLateSyncRejectedEvent;
import com.pte.proctoring.domain.ExamIncident;
import com.pte.proctoring.domain.enums.IncidentOrigin;
import com.pte.proctoring.internal.constant.ExamIncidentConstants;
import com.pte.proctoring.internal.repository.ExamIncidentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Records a LATE_SYNC_REJECTED incident when an answer save is rejected due to deadline expiry.
 * Runs in its own transaction (REQUIRES_NEW) so the incident is persisted even if the caller's
 * transaction rolls back.
 */
@Slf4j
@Component
public class LateSyncIncidentListener {

    private final ExamIncidentRepository incidentRepository;

    public LateSyncIncidentListener(ExamIncidentRepository incidentRepository) {
        this.incidentRepository = incidentRepository;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onLateSyncRejected(AttemptLateSyncRejectedEvent event) {
        // Check if we already recorded this incident (dedup)
        var existing = incidentRepository.findByAttemptPublicIdAndClientEventId(
                event.attemptPublicId(),
                ExamIncidentConstants.INCIDENT_TYPE_LATE_SYNC_REJECTED);
        if (existing.isPresent()) {
            // Already recorded
            return;
        }

        // Create a new incident
        var incident = new ExamIncident();
        incident.setTenantId(event.tenantId());
        incident.setSessionPublicId(event.sessionPublicId());
        incident.setStudentPublicId(event.studentPublicId());
        incident.setAttemptPublicId(event.attemptPublicId());
        incident.setOrigin(IncidentOrigin.REPORTED);
        incident.setType(ExamIncidentConstants.INCIDENT_TYPE_LATE_SYNC_REJECTED);
        incident.setTitle("Answer submitted after deadline");
        incident.setSeverity("WARNING");
        incident.setStatus(ExamIncidentConstants.STATUS_NEW);
        incident.setClientEventId(ExamIncidentConstants.INCIDENT_TYPE_LATE_SYNC_REJECTED);
        incident.setDetectedAt(event.rejectedAt());

        incidentRepository.save(incident);
    }
}
