package com.pte.session.internal.service.staff;

import com.pte.session.domain.ExamSession;
import com.pte.session.internal.dto.response.availability.SessionAvailabilityResponse;
import com.pte.session.internal.dto.response.availability.SessionAvailabilityResponse.BusyMember;
import com.pte.session.internal.exception.capacity.ProctorTimeConflictException;
import com.pte.session.internal.repository.BusyMemberProjection;
import com.pte.session.internal.repository.ExamRegistrationRepository;
import com.pte.session.internal.repository.ExamSessionProctorRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who is already taken during a time window, so pickers can grey them out before a clash is made, and the guard
 * that stops a proctor from being booked into two overlapping exams.
 */
@Service
public class SessionAvailabilityService {

    /** Stands in for "no session to leave out"; no real session has the nil id. */
    private static final UUID NO_SESSION = new UUID(0L, 0L);

    private final ExamRegistrationRepository registrationRepository;
    private final ExamSessionProctorRepository proctorRepository;

    public SessionAvailabilityService(ExamRegistrationRepository registrationRepository,
            ExamSessionProctorRepository proctorRepository) {
        this.registrationRepository = registrationRepository;
        this.proctorRepository = proctorRepository;
    }

    /** An empty answer for an unusable window: there is nothing to clash with yet. */
    @Transactional(readOnly = true)
    public SessionAvailabilityResponse availability(UUID tenantId, Instant opensAt, Instant closesAt,
            UUID excludeSessionPublicId) {
        if (opensAt == null || closesAt == null || !opensAt.isBefore(closesAt)) {
            return new SessionAvailabilityResponse(List.of(), List.of());
        }
        UUID exclude = excludeSessionPublicId == null ? NO_SESSION : excludeSessionPublicId;
        return new SessionAvailabilityResponse(
                toBusy(registrationRepository.findBusyStudents(tenantId, opensAt, closesAt, exclude)),
                toBusy(proctorRepository.findBusyProctors(tenantId, opensAt, closesAt, exclude)));
    }

    /** Refuses a proctor already supervising another exam that overlaps this one. */
    public void requireProctorFree(ExamSession session, UUID proctorPublicId) {
        if (session.getOpensAt() == null || session.getClosesAt() == null) {
            return;
        }
        proctorRepository.findBusyProctors(session.getTenantId(), session.getOpensAt(), session.getClosesAt(),
                        session.getPublicId()).stream()
                .filter(busy -> busy.getMemberPublicId().equals(proctorPublicId))
                .findFirst()
                .ifPresent(busy -> {
                    throw new ProctorTimeConflictException(busy.getSessionPublicId(), busy.getSessionName());
                });
    }

    private static List<BusyMember> toBusy(List<BusyMemberProjection> rows) {
        return rows.stream().map(row -> new BusyMember(row.getMemberPublicId(), row.getSessionPublicId(),
                row.getSessionName(), row.getOpensAt(), row.getClosesAt())).toList();
    }
}
