package com.pte.session.internal.constant;

import java.util.Set;
import java.util.UUID;

/** Centralized codes/labels for session. */
public final class SessionConstants {

    public static final String REPORT_PUBLICATION_REQUIRES_CLOSED_SESSION =
            "REPORT_PUBLICATION_REQUIRES_CLOSED_SESSION";
    public static final String REPORT_PUBLICATION_REQUIRES_CLOSED_SESSION_MESSAGE =
            "Close the exam session before publishing student reports.";
    public static final String GRADING_COHORT_REQUIRES_CLOSED_SESSION =
            "GRADING_COHORT_SESSION_NOT_CLOSED";
    public static final String GRADING_COHORT_REQUIRES_CLOSED_SESSION_MESSAGE =
            "Close the exam session before freezing its grading cohort.";
    public static final String EXAMINER_ASSIGNMENT_REQUIRES_CLOSED_SESSION =
            "EXAMINER_ASSIGNMENT_SESSION_NOT_CLOSED";
    public static final String EXAMINER_ASSIGNMENT_REQUIRES_CLOSED_SESSION_MESSAGE =
            "Close the exam session before assigning examiners.";

    public static final String AI_SCORING_REQUIRES_CLOSED_SESSION =
            "AI_SCORING_SESSION_NOT_CLOSED";
    public static final String AI_SCORING_REQUIRES_CLOSED_SESSION_MESSAGE =
            "Close the exam session before starting AI scoring.";

    public static final String SESSION_NOT_FOUND = "SESSION_NOT_FOUND";
    public static final String ALREADY_ENROLLED = "ALREADY_ENROLLED";
    public static final String MISSING_PHOTO = "MISSING_PHOTO";
    public static final String ALREADY_ASSIGNED = "ALREADY_ASSIGNED";
    public static final String ENROLLMENT_NOT_FOUND = "ENROLLMENT_NOT_FOUND";
    public static final String PROCTOR_ASSIGNMENT_NOT_FOUND = "PROCTOR_ASSIGNMENT_NOT_FOUND";
    public static final String HOST_CONTEXT_REQUIRED = "HOST_CONTEXT_REQUIRED";
    public static final String INVALID_SESSION_WINDOW = "INVALID_SESSION_WINDOW";
    public static final String INVALID_TIMEZONE = "INVALID_TIMEZONE";
    public static final String INVALID_PROCTOR_SCOPE = "INVALID_PROCTOR_SCOPE";
    public static final String NOT_ENTITLED = "NOT_ENTITLED";
    public static final String SESSION_NOT_STARTED = "SESSION_NOT_STARTED";
    public static final String SESSION_NOT_STARTED_FRIENDLY =
            "This exam has not opened yet. Please come back at the scheduled start time.";
    public static final String ATTENDANCE_REQUIRED = "ATTENDANCE_REQUIRED";
    public static final String ATTENDANCE_REQUIRED_FRIENDLY =
            "Your proctor has not checked you in yet. Please wait for check-in, then try again.";
    public static final String SESSION_CLOSED = "SESSION_CLOSED";
    public static final String SESSION_CLOSED_FRIENDLY =
            "This exam has already closed.";
    public static final String INVALID_SESSION_CODE = "INVALID_SESSION_CODE";
    public static final String PROCTOR_NOT_ASSIGNED = "PROCTOR_NOT_ASSIGNED";
    public static final String POLICY_LOCKED = "POLICY_LOCKED";
    public static final String INVALID_POLICY_PATCH = "INVALID_POLICY_PATCH";
    public static final String SESSION_CAPACITY_EXCEEDED = "SESSION_CAPACITY_EXCEEDED";
    public static final String SESSION_CAPACITY_EXCEEDED_FRIENDLY =
            "The selected audience is larger than this exam's capacity.";
    public static final String CLASS_ASSIGNMENT_NOT_ALLOWED = "CLASS_ASSIGNMENT_NOT_ALLOWED";
    public static final String CLASS_ASSIGNMENT_NOT_FOUND = "CLASS_ASSIGNMENT_NOT_FOUND";
    public static final String CLASS_ALREADY_ASSIGNED = "CLASS_ALREADY_ASSIGNED";
    public static final String SESSION_SUBSCRIPTION_NOT_FOUND = "SESSION_SUBSCRIPTION_NOT_FOUND";
    public static final String SUBSCRIPTION_REVOCATION_SCOPE_CONFLICT =
            "SUBSCRIPTION_REVOCATION_SCOPE_CONFLICT";
    public static final String SUBSCRIPTION_REVOCATION_SCOPE_CONFLICT_FRIENDLY =
            "The subscription no longer owns the same exam session scope.";
    public static final String SESSION_SUBSCRIPTION_CHANGED =
            "SESSION_SUBSCRIPTION_CHANGED";
    public static final String SESSION_SUBSCRIPTION_CHANGED_FRIENDLY =
            "This exam subscription changed while the operation was in progress. Refresh and try again.";
    public static final String SESSION_SUBSCRIPTION_NOT_FOUND_FRIENDLY =
            "The selected subscription could not be found or is no longer active.";
    public static final String SESSION_WINDOW_OUTSIDE_SUBSCRIPTION = "SESSION_WINDOW_OUTSIDE_SUBSCRIPTION";
    public static final String SESSION_CAPACITY_EXCEEDS_SUBSCRIPTION = "SESSION_CAPACITY_EXCEEDS_SUBSCRIPTION";
    public static final String SESSION_ENROLLMENTS_EXCEED_SUBSCRIPTION = "SESSION_ENROLLMENTS_EXCEED_SUBSCRIPTION";
    public static final String SESSION_TIME_CONFLICT = "SESSION_TIME_CONFLICT";
    public static final String PROCTOR_TIME_CONFLICT = "PROCTOR_TIME_CONFLICT";
    public static final String PROCTOR_TIME_CONFLICT_FRIENDLY =
            "This proctor already supervises another exam during this time window.";
    public static final String SESSION_TIME_CONFLICT_FRIENDLY =
            "Some students already have another exam during this time window.";
    public static final String EXAM_AUDIENCE_CONFLICT = "EXAM_AUDIENCE_CONFLICT";
    public static final String EXAM_AUDIENCE_CONFLICT_FRIENDLY =
            "Every eligible student conflicts with another exam. Resolve the conflicts and try publishing again.";
    public static final String EXAM_AUDIENCE_RECONCILIATION_FAILED =
            "EXAM_AUDIENCE_RECONCILIATION_FAILED";
    public static final String EXAM_AUDIENCE_RECONCILIATION_FAILED_FRIENDLY =
            "The exam audience could not be reconciled with enrollment. Refresh and try again.";
    public static final String SESSION_NOT_READY_TO_OPEN = "SESSION_NOT_READY_TO_OPEN";
    public static final String SESSION_NOT_OPEN_TO_CLOSE = "SESSION_NOT_OPEN_TO_CLOSE";
    public static final String EXAM_SCHEDULE_NOT_EDITABLE = "EXAM_SCHEDULE_NOT_EDITABLE";
    public static final String EXAM_SCHEDULE_VERSION_CONFLICT = "EXAM_SCHEDULE_VERSION_CONFLICT";
    public static final String EXAM_CLOSE_TIME_NOT_EXTENDED = "EXAM_CLOSE_TIME_NOT_EXTENDED";
    public static final String SESSION_NOT_CANCELLABLE = "SESSION_NOT_CANCELLABLE";
    public static final String EXAM_DRAFT_NOT_DELETABLE = "EXAM_DRAFT_NOT_DELETABLE";
    public static final String EXAM_DRAFT_NOT_EDITABLE = "EXAM_DRAFT_NOT_EDITABLE";
    public static final String EXAM_PREFLIGHT_FAILED = "EXAM_PREFLIGHT_FAILED";
    public static final String EXAM_GENERATION_NOT_READY = "EXAM_GENERATION_NOT_READY";
    public static final String EXAM_RUBRIC_NOT_ACTIVE = "EXAM_RUBRIC_NOT_ACTIVE";
    public static final String EXAM_SKILL_FORMULA_NOT_ACTIVE = "EXAM_SKILL_FORMULA_NOT_ACTIVE";
    public static final String EXAM_DRAFT_VERSION_CONFLICT = "EXAM_DRAFT_VERSION_CONFLICT";
    public static final String EXAM_DRAFT_CONFIGURATION_INVALID = "EXAM_DRAFT_CONFIGURATION_INVALID";
    public static final String AUDIENCE_SOURCE_NOT_FOUND = "AUDIENCE_SOURCE_NOT_FOUND";
    public static final String EXAM_AUDIENCE_LOCKED = "EXAM_AUDIENCE_LOCKED";
    public static final String PROCTOR_ASSIGNMENT_LOCKED = "PROCTOR_ASSIGNMENT_LOCKED";
    public static final String ENROLLED_STUDENT_ALREADY_STARTED = "ENROLLED_STUDENT_ALREADY_STARTED";
    public static final String AUDIENCE_SOURCE_ALREADY_COVERED = "AUDIENCE_SOURCE_ALREADY_COVERED";
    public static final String LEGACY_SESSION_CREATE_REQUIRES_NEW_WORKFLOW =
            "LEGACY_SESSION_CREATE_REQUIRES_NEW_WORKFLOW";
    public static final String EXAM_DRAFT_NOT_EDITABLE_FRIENDLY =
            "This exam can no longer be edited because preparation or publishing has started.";
    public static final String SESSION_NOT_READY_TO_OPEN_FRIENDLY =
            "Publish the exam before opening it for students.";
    public static final String SESSION_NOT_OPEN_TO_CLOSE_FRIENDLY =
            "Only an open exam session can be closed.";
    public static final String EXAM_SCHEDULE_NOT_EDITABLE_FRIENDLY =
            "Only a scheduled or open exam can update its schedule. Refresh the exam and try again.";
    public static final String EXAM_SCHEDULE_VERSION_CONFLICT_FRIENDLY =
            "This exam was changed elsewhere. Refresh it before saving the schedule.";
    public static final String EXAM_CLOSE_TIME_NOT_EXTENDED_FRIENDLY =
            "While an exam is open, only a later close time can be saved.";
    public static final String SESSION_NOT_CANCELLABLE_FRIENDLY =
            "This exam can no longer be cancelled in its current state.";
    public static final String EXAM_DRAFT_NOT_DELETABLE_FRIENDLY =
            "Only an exam that has not been published yet can be deleted.";
    public static final String SESSION_WINDOW_OUTSIDE_SUBSCRIPTION_FRIENDLY =
            "The exam window must fit within the selected subscription period.";
    public static final String SESSION_WINDOW_OUTSIDE_SUBSCRIPTION_RANGE_FRIENDLY =
            "The exam window must fit within the selected subscription period (%s – %s).";
    public static final String SESSION_SUBSCRIPTION_NOT_STARTED = "SESSION_SUBSCRIPTION_NOT_STARTED";
    public static final String SESSION_SUBSCRIPTION_NOT_STARTED_FRIENDLY =
            "This exam cannot open yet: its subscription starts on %s.";
    /** Subscription dates are shown as VN calendar days. */
    public static final java.time.format.DateTimeFormatter CONTRACT_DATE =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
                    .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    public static final String SESSION_CAPACITY_EXCEEDS_SUBSCRIPTION_FRIENDLY =
            "The requested exam capacity is higher than the selected subscription limit.";
    public static final String SESSION_ENROLLMENTS_EXCEED_SUBSCRIPTION_FRIENDLY =
            "This exam already has more enrolled students than the selected subscription allows.";
    public static final String AUDIENCE_SOURCE_NOT_FOUND_FRIENDLY =
            "The selected student, class, or program is not available in this organization.";
    public static final String EXAM_DRAFT_VERSION_CONFLICT_FRIENDLY =
            "This exam draft was changed elsewhere. Refresh it before saving your changes.";
    public static final String EXAM_TEMPLATE_ACTIVE_REQUIRED =
            "Choose an active exam template before saving the draft.";
    public static final String EXAM_GENERATION_KEY_REQUIRED =
            "A generation request key is required. Please try again.";
    public static final String EXAM_SERIES_REQUIRED =
            "Add an exam series before applying a student reuse policy.";
    public static final String PREFLIGHT_TEMPLATE_POOL_INSUFFICIENT = "TEMPLATE_POOL_INSUFFICIENT";
    public static final String PREFLIGHT_AUDIENCE_EMPTY = "AUDIENCE_EMPTY";
    public static final String PREFLIGHT_AUDIENCE_NO_ELIGIBLE = "AUDIENCE_NO_ELIGIBLE";
    public static final String PREFLIGHT_AUDIENCE_CONFLICT_BLOCKED = "AUDIENCE_CONFLICT_BLOCKED";
    public static final String PREFLIGHT_AUDIENCE_MISSING_PHOTO = "AUDIENCE_MISSING_PHOTO";
    /** Every eligible student already sits another exam at this time, so publishing would leave nobody enrolled. */
    public static final String PREFLIGHT_AUDIENCE_ALL_TIME_CONFLICT = "AUDIENCE_ALL_TIME_CONFLICT";
    public static final String AGGREGATE_EXAM_SESSION = "ExamSession";
    public static final String EVENT_EXAM_DRAFT_CREATED = "ExamDraftCreated";
    public static final String EVENT_EXAM_DRAFT_UPDATED = "ExamDraftUpdated";
    public static final String EVENT_EXAM_DRAFT_DELETED = "ExamDraftDeleted";
    public static final String EVENT_EXAM_AUDIENCE_SOURCE_ADDED = "ExamAudienceSourceAdded";
    public static final String EVENT_EXAM_AUDIENCE_SOURCE_REMOVED = "ExamAudienceSourceRemoved";
    public static final String EVENT_EXAM_GENERATED = "ExamGenerated";
    public static final String EVENT_EXAM_PUBLISHED = "ExamPublished";
    public static final String EVENT_EXAM_CANCELLED = "ExamCancelled";
    public static final String EVENT_EXAM_OPENED = "ExamOpened";
    public static final String EVENT_EXAM_CLOSED = "ExamClosed";
    public static final String EVENT_EXAM_AUTO_CLOSED = "ExamAutoClosed";
    public static final String EVENT_EXAM_AUTO_OPENED = "ExamAutoOpened";
    public static final String EVENT_EXAM_SCHEDULE_UPDATED = "ExamScheduleUpdated";
    public static final UUID SYSTEM_ACTOR_USER_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000000");
    public static final String TEMPLATE_REFERENCE_REQUIRED = "Template reference is required";
    public static final String AUDIENCE_SOURCE_TYPE_REQUIRED = "Audience source type is required";
    public static final String AUDIENCE_SOURCE_REFERENCE_REQUIRED = "Audience source reference is required";
    public static final String AUDIENCE_SOURCES_REQUIRED = "At least one audience source is required";
    public static final String AUDIENCE_SOURCES_TOO_MANY = "Too many audience sources in one request";
    public static final int MAX_AUDIENCE_SOURCES_PER_REQUEST = 2000;

    public static final String PROCTOR_REFERENCE_REQUIRED = "Proctor reference is required";
    public static final String AT_LEAST_ONE_STUDENT_REQUIRED = "At least one student is required";
    public static final String SESSION_NAME_REQUIRED = "Session name is required";
    public static final String SKILLS_REQUIRED = "At least one skill is required";
    public static final Set<String> SUPPORTED_EXAM_SKILLS =
            Set.of("SPEAKING", "WRITING", "READING", "LISTENING");
    public static final String CEFR_TARGET_UNKNOWN_LEVEL = "CEFR level must be one of A1, A2, B1, B2, C1, C2";
    public static final String CEFR_TARGET_DUPLICATE_LEVEL = "A CEFR level can appear only once";
    public static final String CEFR_TARGET_NOT_100 = "The CEFR percentages must sum to 100";
    public static final String SKILLS_SIZE_INVALID = "Between 1 and 4 skills must be selected";
    public static final String PROCTORS_SIZE_INVALID = "At most 50 proctors can be assigned when creating an exam";
    public static final String SKILLS_DUPLICATE ="Select each skill only once.";
    public static final String SKILLS_NOT_IN_TEMPLATE = "Choose only skills included in the selected exam template.";
    public static final String SKILLS_FULL_TEMPLATE_REQUIRED =
            "Mock and official exams must include every skill in the selected template.";
    public static final String TEMPLATE_SKILLS_UNAVAILABLE =
            "The selected exam template does not contain any supported skills.";
    public static final String RETRY_COUNT_INVALID = "Each student can take an exam only once, so the retry count must be 0.";
    public static final String SUBSCRIPTION_REFERENCE_REQUIRED = "Subscription reference is required";
    public static final String OPEN_TIME_REQUIRED = "Open time is required";
    public static final String OPEN_TIME_FUTURE = "Open time must be in the future";
    public static final String CLOSE_TIME_REQUIRED = "Close time is required";
    public static final String CAPACITY_POSITIVE = "Capacity must be positive";
    public static final String CAPACITY_REQUIRED = "Capacity is required";
    public static final String STUDENT_REFERENCE_REQUIRED = "Student reference is required";
    public static final String REPLAY_POLICY_LIMIT_POSITIVE = "Replay policy limit must be positive if provided";
    public static final String CLASS_REFERENCE_REQUIRED = "Class reference is required";
    public static final String EXAM_PREFLIGHT_FRIENDLY =
            "This exam is not ready yet. Review the highlighted template, package, schedule, or student conflicts.";
    public static final String EXAM_GENERATION_FRIENDLY =
            "The exam is still being prepared. Please wait until generation finishes before publishing it.";
    public static final String EXAM_RUBRIC_NOT_ACTIVE_FRIENDLY =
            "No scoring rubric is active yet, so the exam cannot be generated. Ask the platform team to activate one.";
    public static final String EXAM_SKILL_FORMULA_NOT_ACTIVE_FRIENDLY =
            "No skill score formula is active yet, so the exam cannot be generated. Ask the platform team to activate one.";
    public static final String EXAM_AUDIENCE_LOCKED_FRIENDLY =
            "Students can't be added or removed while the exam is being prepared or running. Try again before it starts or after it ends.";
    public static final String PROCTOR_ASSIGNMENT_LOCKED_FRIENDLY =
            "Proctors can't be added once the exam has started or ended.";
    public static final String ENROLLED_STUDENT_ALREADY_STARTED_FRIENDLY =
            "This student already started the exam, so they can't be removed from it.";
    public static final String AUDIENCE_SOURCE_ALREADY_COVERED_FRIENDLY =
            "This student or class is already included through a class or program added to this exam.";
    public static final String LEGACY_SESSION_CREATE_FRIENDLY =
            "This exam creation form is outdated. Start the exam from the new workflow so the template, audience, and student rules can be checked before publishing.";
    public static final String PREFLIGHT_AUDIENCE_CHANGED = "AUDIENCE_CHANGED_REQUIRES_REGENERATION";

    public static final String LIMITED_REPLAY_COUNT_INVALID = "Limited replay count must be >= 1";
    public static final String EXAM_POLICY_INCOMPLETE = "ExamPolicy is incomplete — expected all fields set together";
    public static final String SESSION_CODE_GENERATION_FAILED = "Could not generate a unique exam session code";
    public static final String LOCKDOWN_MODE_INVALID_FOR_EXAM_MODE = "LOCKDOWN_MODE_INVALID_FOR_EXAM_MODE";
    public static final String LOCKDOWN_MODE_INVALID_FOR_EXAM_MODE_FRIENDLY =
            "The selected lockdown mode is not allowed for this exam mode.";
    public static final String LOCKDOWN_MODE_REQUIRED = "LOCKDOWN_MODE_REQUIRED";
    public static final String LOCKDOWN_MODE_REQUIRED_FRIENDLY =
            "A lockdown mode must be resolved before this exam can be opened.";
    public static final String SESSION_CAPACITY_EXCEEDS_SUBSCRIPTION_DETAIL =
            "Session capacity %d exceeds subscription cap %d";
    public static final String SESSION_ENROLLMENTS_EXCEED_SUBSCRIPTION_DETAIL =
            "Enrollment count %d exceeds subscription cap %d";
    public static final String SESSION_TIME_CONFLICT_DETAIL =
            "Session time conflicts with existing session %s";
    public static final String PUBLISHED_EXAM_OPTIONS_READ_FAILED = "Published exam options could not be read";

    private SessionConstants() {
    }

    /** Version tag of the seeded random exam generator, reported by the generation endpoint. */
    public static final String EXAM_GENERATION_ALGORITHM = "PTE_SEEDED_V1";

    public static final String GRADING_ALREADY_FROZEN = "Grading of this session is already frozen";
    public static final String PUBLICATION_ALREADY_LOCKED = "Another publication already locked this session";
}
