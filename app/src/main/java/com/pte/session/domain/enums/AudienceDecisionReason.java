package com.pte.session.domain.enums;

public enum AudienceDecisionReason {
    DUPLICATE_SOURCE,
    ALREADY_ASSIGNED,
    ALREADY_STARTED,
    SCHEDULE_OVERLAP,
    OUTSIDE_TENANT,
    CAPACITY_EXCEEDED,
    /** The student has no reference photo, so a proctor could not check them in by eye. */
    MISSING_PHOTO
}
