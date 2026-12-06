package com.pte.shared.config;

import java.util.Map;

/**
 * Names and descriptions of the groups in the API docs (Swagger UI), one per controller.
 *
 * <p>A controller that is not listed still shows up: {@link #of(Class)} builds its group from the package
 * (module) and the class name, so a new controller never disappears from the docs; add a line here to give it a
 * proper title and description.
 */
final class ApiDocsTags {

    record Entry(String module, String title, String description) {
        String name() {
            return module + " - " + title;
        }
    }

    private static Entry e(String module, String title, String description) {
        return new Entry(module, title, description);
    }

    private static final Map<String, Entry> BY_CONTROLLER = Map.ofEntries(
            // Identity
            Map.entry("AuthController", e("Identity", "Authentication", "Sign in, refresh and revoke tokens, read the current user, and reset a password.")),
            Map.entry("UserController", e("Identity", "Users", "Accounts of a tenant (hosts, staff, students): create, update, activate and deactivate.")),
            Map.entry("PlatformUserController", e("Identity", "Platform users", "Accounts of platform staff (admins, managers, academic staff, authors).")),
            Map.entry("PlatformUserDirectoryController", e("Identity", "Platform user directory", "Search platform staff accounts, for example to pick an assignee.")),
            Map.entry("ExamStaffProfileController", e("Identity", "Exam staff profiles", "Profile data of examiner and proctor accounts.")),

            // Tenancy
            Map.entry("OrganizationController", e("Tenancy", "Organizations", "Tenant organizations and their lifecycle (activate, suspend, host accounts).")),
            Map.entry("StudentQuotaController", e("Tenancy", "Student quota", "How many student accounts a tenant may hold under its plan, and how many it uses.")),
            Map.entry("PublicLocationController", e("Tenancy", "Locations (public)", "Province and ward lists for the public application form. No sign-in needed.")),
            Map.entry("HostLocationController", e("Tenancy", "Locations (host)", "Province and ward lists for signed-in hosts.")),

            // Billing
            Map.entry("PlanController", e("Billing", "Plans", "Subscription plans: public list, plus plan management for platform admins.")),
            Map.entry("SubscriptionController", e("Billing", "Subscriptions", "A tenant's subscription: current plan, status, upgrade and cancel.")),
            Map.entry("OrderController", e("Billing", "Orders", "Plan purchase orders and their PayOS payment links.")),
            Map.entry("PayOsWebhookController", e("Billing", "PayOS webhook", "Payment result callback sent by PayOS. Public; the body is verified by signature.")),
            Map.entry("PlatformCommercialController", e("Billing", "Commercial overview", "Platform-wide view of orders and revenue.")),
            Map.entry("PlatformSettingController", e("Billing", "Platform settings", "Platform-wide settings read and changed by platform admins.")),
            Map.entry("TenantApplicationController", e("Billing", "Tenant applications", "An organization applies to become a tenant; platform staff review, approve or reject it.")),
            Map.entry("AdminApplicationQuestionController", e("Billing", "Application form questions", "Platform admins manage the questions of the public tenant application form.")),
            Map.entry("LicenseCodeController", e("Billing", "License codes", "A tenant's license codes.")),
            Map.entry("LicenseCodeRedeemController", e("Billing", "License code redemption", "Redeem a license code.")),
            Map.entry("AdminLicenseCodeController", e("Billing", "License codes (admin)", "Platform admins issue, list and revoke license codes.")),
            Map.entry("AdminLicenseGrantController", e("Billing", "License grants (admin)", "Platform admins grant licenses to tenants.")),
            Map.entry("AiCapabilityController", e("Billing", "AI capabilities", "Which AI features the caller's plan allows.")),

            // Question bank
            Map.entry("QuestionController", e("Question bank", "Questions", "Question bank items: create, edit, review, publish and retire.")),
            Map.entry("QuestionTypeController", e("Question bank", "Question types", "PTE question types and their runtime contract.")),
            Map.entry("TaskTypeController", e("Question bank", "Task types", "Task types that questions belong to, including custom ones.")),
            Map.entry("QuestionGenerationController", e("Question bank", "Question generation jobs", "Start and follow AI jobs that generate questions.")),
            Map.entry("QuestionGenerationBatchController", e("Question bank", "Question generation batches", "Generate many questions in one batch.")),
            Map.entry("QuestionGenerationBatchPauseController", e("Question bank", "Generation batch pause", "Pause and resume a generation batch.")),
            Map.entry("QuestionVoiceController", e("Question bank", "Question voices", "Text-to-speech voices for audio questions.")),
            Map.entry("GenerationPresetController", e("Question bank", "Generation presets", "Saved presets for AI question generation.")),
            Map.entry("AiPromptVersionController", e("Question bank", "AI prompt versions", "Versions of the prompts used by question generation.")),
            Map.entry("AiAdminController", e("Question bank", "AI overview", "Status, usage and cost overview of AI generation for platform admins.")),

            // AI settings
            Map.entry("AiProviderController", e("AI settings", "AI providers", "AI providers, models and keys.")),
            Map.entry("AiFeatureController", e("AI settings", "AI features", "AI features and the provider and model bound to each.")),

            // Assessment
            Map.entry("ExamDefinitionController", e("Assessment", "Exam definitions", "Exam definitions: parts, items, publishing.")),
            Map.entry("HostExamTemplateController", e("Assessment", "Host exam templates", "Exam templates a host builds from the platform question bank.")),
            Map.entry("BlueprintController", e("Assessment", "Exam blueprints", "Blueprints that describe how an exam is put together.")),
            Map.entry("SnapshotController", e("Assessment", "Exam snapshots", "The frozen copy of an exam used by a session.")),

            // Session
            Map.entry("SessionController", e("Session", "Exam sessions", "Plan and run an exam session: create, schedule, open, close, status, audience.")),
            Map.entry("SessionClassController", e("Session", "Session classes", "Classes invited to an exam session.")),
            Map.entry("EnrollmentController", e("Session", "Session enrollments", "Students enrolled in an exam session.")),
            Map.entry("StudentEnrollmentController", e("Session", "Student enrollments", "Sessions a student is enrolled in.")),
            Map.entry("StudentSessionController", e("Session", "Student session lookup", "A student resolves an exam session from its code.")),
            Map.entry("ProctorAssignmentController", e("Session", "Proctor assignments", "Assign proctors to an exam session.")),
            Map.entry("ProctorAssignmentQueryController", e("Session", "My proctor assignments", "Sessions assigned to the signed-in proctor.")),

            // Attempt
            Map.entry("AttemptController", e("Attempt", "Exam attempts", "A student takes an exam: start, read content, save answers, submit.")),
            Map.entry("HeartbeatController", e("Attempt", "Attempt heartbeat", "Keep-alive signal an attempt sends while it runs.")),
            Map.entry("DemoAnswerController", e("Attempt", "Demo answers", "Sample answer for an item of an attempt.")),

            // Proctoring
            Map.entry("AttendanceController", e("Proctoring", "Attendance", "Check-in and attendance records of an exam session.")),
            Map.entry("ExamIncidentController", e("Proctoring", "Exam incidents", "Incidents raised while a session runs.")),
            Map.entry("ProctorAttemptController", e("Proctoring", "Proctor attempt control", "Proctor actions on a student's attempt.")),
            Map.entry("AttemptEvidenceController", e("Proctoring", "Attempt evidence", "Security violations recorded during an attempt.")),
            Map.entry("ViolationAuditController", e("Proctoring", "Violation audit", "Violations recorded in an exam session, for review.")),

            // Scoring
            Map.entry("ScoringCommandController", e("Scoring", "Scoring command", "The host starts scoring of a closed session (AI scoring and objective fallback).")),
            Map.entry("ScoringReviewController", e("Scoring", "Answer score review", "Review and override the score of a single answer.")),
            Map.entry("HostScoreReviewController", e("Scoring", "Host score review", "The host reviews the scores of a closed session before publishing.")),
            Map.entry("ExaminerAssignmentController", e("Scoring", "Examiner assignments", "Assign examiners to an exam session.")),
            Map.entry("ExaminerWorkController", e("Scoring", "Examiner work", "The examiner's queue: claim answers, score them, submit.")),
            Map.entry("HostExaminerIssueController", e("Scoring", "Examiner issues", "The host resolves issues raised on examiner work.")),
            Map.entry("RubricReadController", e("Scoring", "Scoring rubrics (read)", "Read rubric versions used for scoring.")),
            Map.entry("RubricVersionController", e("Scoring", "Scoring rubric versions", "Create, publish and retire rubric versions.")),
            Map.entry("RubricSimulationController", e("Scoring", "Rubric simulation", "Try a rubric version on sample input.")),

            // Reporting
            Map.entry("ReportController", e("Reporting", "Attempt reports", "Result report of an attempt.")),
            Map.entry("ReportPublishController", e("Reporting", "Score publishing", "Publish the scores of a session to its students.")),
            Map.entry("ScoreExplanationController", e("Reporting", "Score explanation", "How an attempt's score was put together.")),
            Map.entry("ScoreSimulationController", e("Reporting", "Score simulation", "Simulate scores for what-if checks.")),

            // Enrollment (programs and classes)
            Map.entry("ProgramController", e("Enrollment", "Programs", "Programs of an organization.")),
            Map.entry("ClassController", e("Enrollment", "Classes", "Classes of a program and their students.")),
            Map.entry("ClassMembershipController", e("Enrollment", "Class memberships", "Look up class memberships.")),
            Map.entry("StudentRosterController", e("Enrollment", "Student roster", "Paged roster of a tenant's students.")),

            // Exam staff / overview
            Map.entry("StaffWorkspaceController", e("Exam staff", "Staff workspace", "Home data for an examiner or proctor.")),
            Map.entry("StudentWorkspaceController", e("Overview", "Student workspace", "Home and performance data of a student.")),
            Map.entry("HostDashboardController", e("Overview", "Host dashboard", "Dashboard of a tenant: learners, quota, exams, grading, billing, support.")),
            Map.entry("AdminDashboardController", e("Overview", "Platform dashboard", "Dashboard of the platform, one section per area, hidden per caller role.")),

            // Practice (student practice app) and chat
            Map.entry("PracticeCatalogController", e("Practice", "Practice catalog", "Question types and tasks a student can practise, with what the student's plan unlocks.")),
            Map.entry("PracticeSessionController", e("Practice", "Practice sessions", "A student practises: start a session, answer, get AI feedback and finish.")),
            Map.entry("PracticeEntitlementController", e("Practice", "Practice entitlement", "Whether the student may practise, and until when.")),
            Map.entry("PracticeProfileController", e("Practice", "Practice profile", "The student's practice profile and goals.")),
            Map.entry("PracticeProgressController", e("Practice", "Practice progress", "Progress and score history of a student's practice.")),
            Map.entry("PracticeMockTestController", e("Practice", "Practice mock tests", "A student takes a mock test.")),
            Map.entry("PracticeMockTestAdminController", e("Practice", "Practice mock tests (admin)", "Platform staff manage the mock tests offered to students.")),
            Map.entry("ChatController", e("Chat", "Student chat", "A student asks the AI tutor about a question; daily limits apply.")),
            Map.entry("ChatAdminUsageController", e("Chat", "Chat usage (admin)", "Usage and estimated cost of the student chat, for platform admins.")),

            // Notification, support, media, audit
            Map.entry("AnnouncementController", e("Notification", "Announcements", "Create, publish and read announcements.")),
            Map.entry("InboxController", e("Notification", "Notification inbox", "The signed-in user's notification inbox.")),
            Map.entry("NotificationLogController", e("Notification", "Notification log", "Delivery log of sent notifications.")),
            Map.entry("HostSupportTicketController", e("Support", "Support tickets (host)", "A host raises and follows support tickets.")),
            Map.entry("AdminSupportTicketController", e("Support", "Support tickets (admin)", "Platform staff answer and close support tickets.")),
            Map.entry("MediaController", e("Media", "Media objects", "Signed links to upload and read audio, images and recordings.")),
            Map.entry("AuditLogController", e("Audit", "Audit log (tenant)", "The tenant's audit trail.")),
            Map.entry("PlatformAuditLogController", e("Audit", "Audit log (platform)", "The platform-wide audit trail."))
    );

    private ApiDocsTags() {
    }

    static Entry of(Class<?> controller) {
        Entry known = BY_CONTROLLER.get(controller.getSimpleName());
        if (known != null) {
            return known;
        }
        // Unlisted controller: module from the package (com.pte.<module>...), title from the class name.
        String[] parts = controller.getPackageName().split("\\.");
        String module = parts.length > 2 ? capitalize(parts[2]) : "Other";
        String title = ApiDocsCustomizer.humanize(controller.getSimpleName().replaceAll("Controller$", ""));
        return new Entry(module, title, "");
    }

    static Iterable<Entry> all() {
        return BY_CONTROLLER.values();
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
