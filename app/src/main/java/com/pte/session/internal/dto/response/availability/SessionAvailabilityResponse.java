package com.pte.session.internal.dto.response.availability;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Who is already taken in a time window: students enrolled in, and proctors assigned to, an overlapping exam. */
public record SessionAvailabilityResponse(List<BusyMember> students, List<BusyMember> proctors) {

    /** One person and the overlapping exam that takes them; a person busy twice is listed once per exam. */
    public record BusyMember(UUID memberPublicId, UUID sessionPublicId, String sessionName, Instant opensAt,
            Instant closesAt) {
    }
}
