package com.pte.shared;

import java.util.UUID;

/**
 * Narrow read port that lets identity ask whether a student's reference photo is still needed by an exam. The
 * session module provides the implementation; identity depends on this contract instead of on session.
 */
public interface StudentPhotoUsagePort {

    /**
     * Whether the student is a candidate, eligible or enrolled in a session of the organization that is not yet
     * finished (draft, ready, scheduled or open). Excluded, closed and cancelled sessions do not count.
     */
    boolean isInUnfinishedSession(UUID studentPublicId, UUID tenantId);
}
