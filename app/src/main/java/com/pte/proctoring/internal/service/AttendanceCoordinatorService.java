package com.pte.proctoring.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.dto.response.MonitoringAttemptView;
import com.pte.identity.IdentityService;
import com.pte.identity.StudentPhotoLookupService;
import com.pte.identity.dto.response.StudentDisplayNameView;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.proctoring.internal.exception.AbsentAfterAttemptException;
import com.pte.session.SessionService;
import com.pte.session.dto.request.RecordAttendanceRequest;
import com.pte.session.dto.request.RecordIdentityVerificationRequest;
import com.pte.session.dto.response.AttendanceCommandReceiptView;
import com.pte.session.dto.response.AttendanceHistoryItemView;
import com.pte.session.dto.response.AttendanceHistoryView;
import com.pte.session.dto.response.AttendancePageView;
import com.pte.session.dto.response.AttendanceRowView;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class AttendanceCoordinatorService {

    private final SessionService sessionService;
    private final AttemptService attemptService;
    private final IdentityService identityService;
    private final StudentPhotoLookupService studentPhotoLookupService;

    public AttendanceCoordinatorService(
            SessionService sessionService,
            AttemptService attemptService,
            IdentityService identityService,
            StudentPhotoLookupService studentPhotoLookupService) {
        this.sessionService = sessionService;
        this.attemptService = attemptService;
        this.identityService = identityService;
        this.studentPhotoLookupService = studentPhotoLookupService;
    }

    public AttendancePageView getAttendanceRoster(
            UUID sessionPublicId,
            String status,
            String search,
            int page,
            int size,
            CurrentUser caller,
            boolean isHost) {

        AttendancePageView baseView = sessionService.getAttendanceRoster(sessionPublicId, status, search, page, size, caller, isHost);

        if (baseView.data() == null || baseView.data().isEmpty()) {
            return baseView;
        }

        List<UUID> studentIds = baseView.data().stream()
                .map(AttendanceRowView::studentPublicId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<UUID, MonitoringAttemptView> attemptMap;
        try {
            attemptMap = attemptService.getLatestAttemptsForStudents(sessionPublicId, caller.tenantId(), studentIds);
        } catch (Exception e) {
            attemptMap = Collections.emptyMap();
        }

        Map<UUID, StudentDisplayNameView> nameMap;
        try {
            nameMap = identityService.getStudentDisplayNames(caller.tenantId(), studentIds);
        } catch (Exception e) {
            nameMap = Collections.emptyMap();
        }

        Map<UUID, StudentPhotoUrls> photoMap;
        try {
            photoMap = studentPhotoLookupService.findPhotoUrls(caller.tenantId(), studentIds);
        } catch (Exception e) {
            // A photo outage must not take the roster (and attendance marking) down; rows just show no photo.
            photoMap = Collections.emptyMap();
        }

        Map<UUID, StudentPhotoUrls> finalPhotoMap = photoMap != null ? photoMap : Collections.emptyMap();
        Map<UUID, MonitoringAttemptView> finalAttemptMap = attemptMap != null ? attemptMap : Collections.emptyMap();
        Map<UUID, StudentDisplayNameView> finalNameMap = nameMap != null ? nameMap : Collections.emptyMap();

        List<AttendanceRowView> enrichedRows = baseView.data().stream().map(row -> {
            MonitoringAttemptView attempt = finalAttemptMap.get(row.studentPublicId());
            String activityStatus = attempt != null && attempt.status() != null ? attempt.status().name() : null;
            Instant activityAt = null;
            if (attempt != null) {
                if (attempt.lastSeenAt() != null) {
                    activityAt = attempt.lastSeenAt();
                } else if (attempt.submittedAt() != null) {
                    activityAt = attempt.submittedAt();
                } else {
                    activityAt = attempt.startedAt();
                }
            }

            StudentPhotoUrls photo = finalPhotoMap.get(row.studentPublicId());
            String displayName = row.displayName();
            String email = row.email();
            if ((displayName == null || displayName.isBlank()) && finalNameMap.containsKey(row.studentPublicId())) {
                displayName = finalNameMap.get(row.studentPublicId()).displayName();
                email = finalNameMap.get(row.studentPublicId()).email();
            }

            return new AttendanceRowView(
                    row.studentPublicId(),
                    row.enrollmentPublicId(),
                    displayName,
                    email,
                    row.status(),
                    row.version(),
                    row.lastActorPublicId(),
                    row.lastActorRole(),
                    row.lastActionAt(),
                    row.lastReasonOrNote(),
                    row.canEdit(),
                    row.blockingReason(),
                    activityStatus,
                    activityAt,
                    attempt != null ? attempt.attemptPublicId() : null,
                    row.identityStatus(),
                    row.identityNote(),
                    photo != null ? photo.thumbnailUrl() : null,
                    photo != null ? photo.url() : null
            );
        }).toList();

        return new AttendancePageView(
                baseView.sessionPublicId(),
                enrichedRows,
                baseView.meta(),
                baseView.summary(),
                baseView.canEditSession(),
                baseView.sessionBlockingReason(),
                baseView.asOf(),
                baseView.opensAt(),
                baseView.closesAt(),
                baseView.attendanceWindowOpensAt()
        );
    }

    public AttendanceCommandReceiptView recordAttendance(
            UUID sessionPublicId,
            UUID studentPublicId,
            RecordAttendanceRequest request,
            CurrentUser caller,
            boolean isHost) {
        if (request.marksAbsent()) {
            requireNoStartedAttempt(sessionPublicId, studentPublicId, caller);
        }
        return sessionService.recordAttendance(sessionPublicId, studentPublicId, request, caller, isHost);
    }

    /** A student who started or submitted the exam is, by definition, not absent. */
    private void requireNoStartedAttempt(UUID sessionPublicId, UUID studentPublicId, CurrentUser caller) {
        MonitoringAttemptView attempt = attemptService
                .getLatestAttemptsForStudents(sessionPublicId, caller.tenantId(), List.of(studentPublicId))
                .get(studentPublicId);
        if (attempt != null
                && (attempt.status() == AttemptStatus.IN_PROGRESS || attempt.status() == AttemptStatus.SUBMITTED)) {
            throw new AbsentAfterAttemptException();
        }
    }

    public AttendanceCommandReceiptView getReceipt(
            UUID sessionPublicId,
            UUID requestPublicId,
            CurrentUser caller,
            boolean isHost) {
        return sessionService.getAttendanceReceipt(sessionPublicId, requestPublicId, caller, isHost);
    }

    public AttendanceHistoryView getHistory(
            UUID sessionPublicId,
            UUID studentPublicId,
            int page,
            int size,
            CurrentUser caller,
            boolean isHost) {

        AttendanceHistoryView historyView = sessionService.getAttendanceHistory(sessionPublicId, studentPublicId, page, size, caller, isHost);

        if (historyView.data() == null || historyView.data().isEmpty()) {
            return historyView;
        }

        List<UUID> actorIds = historyView.data().stream()
                .map(AttendanceHistoryItemView::actorPublicId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<UUID, StudentDisplayNameView> actorNames;
        try {
            actorNames = identityService.getStudentDisplayNames(caller.tenantId(), actorIds);
        } catch (Exception e) {
            actorNames = Collections.emptyMap();
        }

        Map<UUID, StudentDisplayNameView> finalActorNames = actorNames != null ? actorNames : Collections.emptyMap();

        List<AttendanceHistoryItemView> enrichedItems = historyView.data().stream().map(item -> {
            String actorName = finalActorNames.containsKey(item.actorPublicId())
                    ? finalActorNames.get(item.actorPublicId()).displayName()
                    : null;
            return new AttendanceHistoryItemView(
                    item.id(),
                    item.requestPublicId(),
                    item.studentPublicId(),
                    item.enrollmentPublicId(),
                    item.actorPublicId(),
                    actorName,
                    item.actorRole(),
                    item.appliedVersion(),
                    item.previousStatus(),
                    item.newStatus(),
                    item.reasonOrNote(),
                    item.serverActionAt()
            );
        }).toList();

        return new AttendanceHistoryView(
                historyView.sessionPublicId(),
                historyView.studentPublicId(),
                enrichedItems,
                historyView.meta(),
                historyView.asOf()
        );
    }

    public AttendanceRowView recordIdentityVerification(
            UUID sessionPublicId,
            UUID studentPublicId,
            RecordIdentityVerificationRequest request,
            CurrentUser caller,
            boolean isHost) {
        return sessionService.recordIdentityVerification(sessionPublicId, studentPublicId, request, caller, isHost);
    }
}
