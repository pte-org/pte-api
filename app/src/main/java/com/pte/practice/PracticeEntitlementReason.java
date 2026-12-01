package com.pte.practice;

/**
 * Why a student's practice is locked, or null when unlocked.
 * Maps to PracticeEntitlementResponse.reason().
 */
public enum PracticeEntitlementReason {
    ORG_SUSPENDED,
    NO_SUBSCRIPTION,
    QUOTA_EXCEEDED,
    STUDENT_INACTIVE,
    NOT_STUDENT
}
