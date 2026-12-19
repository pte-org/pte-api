package com.pte.session.internal.service;

import com.pte.session.internal.service.draft.SessionCodeGenerator;
import com.pte.assessment.AssessmentService;
import com.pte.assessment.dto.response.SnapshotResponse;
import com.pte.billing.BillingService;
import com.pte.billing.SubscriptionView;
import com.pte.billing.domain.enums.ActivationSource;
import com.pte.billing.domain.enums.SubscriptionStatus;
import com.pte.session.domain.ExamRegistration;
import com.pte.session.domain.ExamPolicy;
import com.pte.session.domain.ExamSession;
import com.pte.session.domain.enums.ExamMode;
import com.pte.session.domain.enums.LockdownMode;
import com.pte.session.domain.enums.ReplayPolicyType;
import com.pte.session.domain.enums.SessionStatus;
import com.pte.session.dto.event.SessionCancelledEvent;
import com.pte.session.dto.response.ExamPolicyResponse;
import com.pte.session.internal.dto.request.ChangeSubscriptionRequest;
import com.pte.session.internal.dto.request.CreateSessionRequest;
import com.pte.session.internal.dto.request.PatchExamPolicyRequest;
import com.pte.session.internal.dto.response.SessionResponse;
import com.pte.session.internal.exception.draft.PolicyLockedException;
import com.pte.session.internal.exception.capacity.SessionSubscriptionCapacityException;
import com.pte.session.internal.exception.capacity.SessionSubscriptionNotFoundException;
import com.pte.session.internal.exception.capacity.SessionTimeConflictException;
import com.pte.session.internal.exception.enrollment.NotEntitledException;
import com.pte.session.internal.exception.lifecycle.SessionClosedException;
import com.pte.session.internal.exception.lifecycle.SessionNotStartedException;
import com.pte.session.internal.exception.lifecycle.SessionNotClosedForExaminerAssignmentException;
import com.pte.session.internal.exception.lifecycle.SessionNotClosedForReportPublicationException;
import com.pte.session.internal.exception.lifecycle.SessionNotOpenToCloseException;
import com.pte.session.internal.exception.capacity.SessionWindowOutsideSubscriptionException;
import com.pte.session.internal.mapper.SessionMapper;
import com.pte.session.domain.enums.AudienceMemberStatus;
import com.pte.session.internal.repository.ExamRegistrationRepository;
import com.pte.session.internal.repository.ExamSessionRepository;
import com.pte.session.internal.service.lifecycle.SessionAccess;
import com.pte.session.internal.service.lifecycle.SessionCreationService;
import com.pte.session.internal.service.lifecycle.SessionPolicyService;
import com.pte.session.internal.service.lifecycle.SessionScheduleService;
import com.pte.session.internal.service.lifecycle.SessionReadService;
import com.pte.session.internal.service.lifecycle.SessionReminderService;
import com.pte.session.internal.service.lifecycle.SessionRevocationService;
import com.pte.session.dto.event.SessionClosedEvent;
import com.pte.session.internal.service.lifecycle.SessionStateService;
import com.pte.session.internal.service.lifecycle.SessionSubscriptionRules;
import com.pte.session.internal.service.lifecycle.SessionSubscriptionService;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.audit.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Session creation is gated by an active {@link BillingService} subscription
 * (window/capacity/overlap — ported from the subscription-billing branch)
 * before generating a fresh random exam through an in-process
 * {@link AssessmentService#generateAndPublish} call (Plan B — no
 * cache/ref table needed now that assessment lives in the same app).
 */
@ExtendWith(MockitoExtension.class)
class SessionLifecycleServiceTest {

    @Mock
    private ExamSessionRepository sessionRepository;

    @Mock
    private ExamRegistrationRepository registrationRepository;

    @Mock
    private AssessmentService assessmentService;

    @Mock
    private BillingService billingService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private SessionCodeGenerator sessionCodeGenerator;

    private static final UUID ACTIVE_RUBRIC = UUID.randomUUID();
    private static final UUID ACTIVE_FORMULA = UUID.randomUUID();
    private SessionLifecycleService service;
    private UUID tenantId;
    private UUID subscriptionId;
    private UUID licenseKeyId;
    private CurrentUser hostAdmin;

    @BeforeEach
    void setUp() {
        SessionAccess access = new SessionAccess(sessionRepository);
        SessionSubscriptionRules subscriptions = new SessionSubscriptionRules(sessionRepository, billingService, com.pte.TestClocks.fixed());
        service = new SessionLifecycleService(access,
                new SessionCreationService(sessionRepository, assessmentService, sessionCodeGenerator,
                        access, subscriptions, null,
                        new com.pte.session.internal.service.draft.ExamScoringPins(() -> Optional.of(ACTIVE_RUBRIC),
                                () -> Optional.of(ACTIVE_FORMULA))),
                new SessionSubscriptionService(sessionRepository, registrationRepository, billingService,
                        access, subscriptions),
                new SessionStateService(sessionRepository, access, subscriptions, auditLogService, eventPublisher,
                        com.pte.TestClocks.fixed()),
                new SessionPolicyService(sessionRepository, access, com.pte.TestClocks.fixed()),
                new SessionScheduleService(sessionRepository, access, subscriptions, auditLogService,
                        com.pte.TestClocks.fixed()),
                new SessionReadService(sessionRepository, access),
                new SessionReminderService(sessionRepository),
                new SessionRevocationService(sessionRepository, eventPublisher, com.pte.TestClocks.fixed()),
                new SessionOperationGuardService(sessionRepository, com.pte.TestClocks.fixed(), null));
        tenantId = UUID.randomUUID();
        subscriptionId = UUID.randomUUID();
        licenseKeyId = UUID.randomUUID();
        hostAdmin = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));
    }

    private SnapshotResponse snapshotSummary() {
        return new SnapshotResponse(UUID.randomUUID(), "Mock Test A", 1, UUID.randomUUID(), UUID.randomUUID(), 1, null, List.of());
    }

    // ------------------------------------------------------------------
    // create — subscription gate (window/capacity/overlap)
    // ------------------------------------------------------------------

    @Test
    void create_rejectsUnknownOrInactiveSubscription_asNotFound() {
        when(billingService.getSchedulableSubscription(subscriptionId, tenantId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(100, futureWindow()), hostAdmin))
                .isInstanceOf(SessionSubscriptionNotFoundException.class);
        verify(assessmentService, never()).generateAndPublish(any(), any(), any());
    }

    @Test
    void create_rejectsWindowOutsideSubscription_asUnprocessable() {
        Instant startsAt = com.pte.TestClocks.fixed().instant().minusSeconds(60);
        SubscriptionView subscription = subscription(startsAt, com.pte.TestClocks.fixed().instant().plusSeconds(100), 200);
        when(billingService.getSchedulableSubscription(subscriptionId, tenantId)).thenReturn(Optional.of(subscription));

        assertThatThrownBy(() -> service.create(request(100,
                new Window(com.pte.TestClocks.fixed().instant().plusSeconds(200), com.pte.TestClocks.fixed().instant().plusSeconds(300))), hostAdmin))
                .isInstanceOf(SessionWindowOutsideSubscriptionException.class);
    }

    @Test
    void create_rejectsCapacityAboveSubscriptionCap_withBothValues() {
        stubActiveSubscription(200);

        assertThatThrownBy(() -> service.create(request(201, futureWindow()), hostAdmin))
                .isInstanceOf(SessionSubscriptionCapacityException.class)
                .hasMessageContaining("201")
                .hasMessageContaining("200");
    }

    @Test
    void create_rejectsApplicationLevelOverlap_withConflictingSession() {
        stubActiveSubscription(200);
        UUID conflictingId = UUID.randomUUID();
        ExamSession conflicting = new ExamSession();
        conflicting.setPublicId(conflictingId);
        when(sessionRepository.findFirstOverlapping(eq(subscriptionId), any(), any(), eq(null)))
                .thenReturn(Optional.of(conflicting));

        assertThatThrownBy(() -> service.create(request(100, futureWindow()), hostAdmin))
                .isInstanceOf(SessionTimeConflictException.class)
                .hasMessageContaining(conflictingId.toString());
        verify(assessmentService, never()).generateAndPublish(any(), any(), any());
        verify(sessionCodeGenerator, never()).generate(any(), any());
    }

    @Test
    void create_persistsGeneratedSnapshotAndSubscriptionLicense() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        UUID snapshotId = UUID.randomUUID();
        when(assessmentService.generateAndPublish(any(), any(), any()))
                .thenReturn(new SnapshotResponse(snapshotId, "Generated", 1, UUID.randomUUID(), UUID.randomUUID(), 1, null, List.of()));
        when(sessionCodeGenerator.generate(eq(tenantId), any())).thenReturn("FPT-261010-K7QM");
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession saved = invocation.getArgument(0);
            saved.setPublicId(UUID.randomUUID());
            return saved;
        });

        SessionResponse response = service.create(request(100, futureWindow()), hostAdmin);

        assertThat(response.examVersionPublicId()).isEqualTo(snapshotId);
        assertThat(response.subscriptionPublicId()).isEqualTo(subscriptionId);
        var captor = ArgumentCaptor.forClass(ExamSession.class);
        verify(sessionRepository).save(captor.capture());
        assertThat(captor.getValue().getLicenseKey()).isEqualTo("LIC-" + licenseKeyId);
        assertThat(captor.getValue().getSessionCode()).isEqualTo("FPT-261010-K7QM");
        assertThat(captor.getValue().getRubricVersionPublicId()).isEqualTo(ACTIVE_RUBRIC);
        assertThat(captor.getValue().getSkillFormulaPublicId()).isEqualTo(ACTIVE_FORMULA);
        assertThat(response.sessionCode()).isEqualTo("FPT-261010-K7QM");
        verify(sessionRepository).flush();
    }

    @Test
    void create_allowsSameWindowForDifferentSubscription() {
        UUID secondSubscriptionId = UUID.randomUUID();
        stubActiveSubscription(200);
        when(billingService.getSchedulableSubscription(secondSubscriptionId, tenantId))
                .thenReturn(Optional.of(subscription(secondSubscriptionId, 200)));
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any()))
                .thenReturn(new SnapshotResponse(UUID.randomUUID(), "Generated", 1, UUID.randomUUID(), UUID.randomUUID(), 1, null, List.of()));
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession saved = invocation.getArgument(0);
            saved.setPublicId(UUID.randomUUID());
            return saved;
        });

        service.create(request(subscriptionId, 100, futureWindow()), hostAdmin);
        service.create(request(secondSubscriptionId, 100, futureWindow()), hostAdmin);

        verify(sessionRepository, org.mockito.Mockito.times(2)).save(any());
    }

    @Test
    void create_translatesDatabaseOverlapRaceToConflict() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any()))
                .thenReturn(new SnapshotResponse(UUID.randomUUID(), "Generated", 1, UUID.randomUUID(), UUID.randomUUID(), 1, null, List.of()));
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession saved = invocation.getArgument(0);
            saved.setPublicId(UUID.randomUUID());
            return saved;
        });
        doThrow(new DataIntegrityViolationException("constraint", new RuntimeException("no_overlap_per_subscription")))
                .when(sessionRepository).flush();

        assertThatThrownBy(() -> service.create(request(100, futureWindow()), hostAdmin))
                .isInstanceOf(SessionTimeConflictException.class);
    }

    // ------------------------------------------------------------------
    // create — lockdown-mode propagation and generation delegation (Plan B)
    // ------------------------------------------------------------------

    @Test
    void create_withoutExamMode_defaultsToOfficialStrict() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any())).thenReturn(snapshotSummary());
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession s = invocation.getArgument(0);
            s.setPublicId(UUID.randomUUID());
            return s;
        });

        SessionResponse response = service.create(
                new CreateSessionRequest("Default Session", subscriptionId, Set.of("SPEAKING"),
                        com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(5400),
                        null, null, 100),
                hostAdmin);

        assertThat(response.examMode()).isEqualTo(ExamMode.OFFICIAL_EXAM);
        assertThat(response.policy().lockdownMode()).isEqualTo("STRICT");
    }

    @Test
    void create_setsLockdownModeToStrict_whenExamModeIsRealExam() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any())).thenReturn(snapshotSummary());
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession s = invocation.getArgument(0);
            s.setPublicId(UUID.randomUUID());
            return s;
        });

        SessionResponse response = service.create(
                new CreateSessionRequest("Real Exam Session", subscriptionId, Set.of("SPEAKING"),
                        com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(5400),
                        ExamMode.OFFICIAL_EXAM, null, 100),
                hostAdmin);

        assertThat(response.policy().lockdownMode()).isEqualTo("STRICT");
    }

    @Test
    void create_withTeacherOverride_nonStrictOnOfficial_rejectedBeforeSave() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any())).thenReturn(snapshotSummary());

        assertThatThrownBy(() -> service.create(
                new CreateSessionRequest("Invalid Combo", subscriptionId, Set.of("SPEAKING"),
                        com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(5400),
                        ExamMode.OFFICIAL_EXAM, LockdownMode.STANDARD, 100),
                hostAdmin))
                .isInstanceOf(com.pte.session.internal.exception.draft.InvalidLockdownModeException.class);

        verify(sessionRepository, never()).save(any());
    }

    @Test
    void create_delegatesToAssessmentGenerateAndPublish_usesReturnedSnapshotPublicId() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        UUID canonicalSnapshotId = UUID.randomUUID();
        Set<String> skills = Set.of("SPEAKING", "WRITING");
        when(assessmentService.generateAndPublish("Session", skills, hostAdmin))
                .thenReturn(new SnapshotResponse(canonicalSnapshotId, "Mock Test A", 1, UUID.randomUUID(), UUID.randomUUID(), 1, null, List.of()));
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            ExamSession s = invocation.getArgument(0);
            s.setPublicId(UUID.randomUUID());
            return s;
        });

        SessionResponse response = service.create(
                new CreateSessionRequest("Session", subscriptionId, skills,
                        com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(5400),
                        ExamMode.OFFICIAL_EXAM, null, 100),
                hostAdmin);

        assertThat(response.examVersionPublicId()).isEqualTo(canonicalSnapshotId);
    }

    @Test
    void create_generationFails_noSessionSaved() {
        stubActiveSubscription(200);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(assessmentService.generateAndPublish(any(), any(), any()))
                .thenThrow(new RuntimeException("insufficient question bank"));

        assertThatThrownBy(() -> service.create(
                new CreateSessionRequest("Session", subscriptionId, Set.of("SPEAKING"),
                        com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(5400),
                        ExamMode.OFFICIAL_EXAM, null, 100),
                hostAdmin))
                .isInstanceOf(RuntimeException.class);

        verify(sessionRepository, never()).save(any());
    }

    @Test
    void create_invalidSkillCount_rejectedByValidation() {
        jakarta.validation.Validator validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();

        CreateSessionRequest empty = new CreateSessionRequest("Session", subscriptionId, Set.of(),
                com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(7200), ExamMode.OFFICIAL_EXAM, null, 100);
        CreateSessionRequest tooMany = new CreateSessionRequest("Session", subscriptionId,
                Set.of("SPEAKING", "WRITING", "READING", "LISTENING", "EXTRA"),
                com.pte.TestClocks.fixed().instant().plusSeconds(3600), com.pte.TestClocks.fixed().instant().plusSeconds(7200), ExamMode.OFFICIAL_EXAM, null, 100);

        assertThat(validator.validate(empty)).isNotEmpty();
        assertThat(validator.validate(tooMany)).isNotEmpty();
    }

    // ------------------------------------------------------------------
    // changeSubscription
    // ------------------------------------------------------------------

    @Test
    void changeSubscription_rejectsAfterSessionOpened() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.changeSubscription(session.getPublicId(),
                new ChangeSubscriptionRequest(UUID.randomUUID()), hostAdmin))
                .isInstanceOf(PolicyLockedException.class);
    }

    @Test
    void changeSubscription_rejectsActualEnrollmentCountAboveNewCap() {
        UUID newSubscriptionId = UUID.randomUUID();
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 500);
        SubscriptionView replacement = subscription(newSubscriptionId, 200);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));
        when(billingService.lockSubscriptions(any(), eq(tenantId)))
                .thenReturn(List.of(subscription(subscriptionId, 500), replacement));
        when(registrationRepository.countBySessionIdAndStatus(session.getId(), AudienceMemberStatus.ENROLLED)).thenReturn(300L);

        assertThatThrownBy(() -> service.changeSubscription(session.getPublicId(),
                new ChangeSubscriptionRequest(newSubscriptionId), hostAdmin))
                .isInstanceOf(SessionSubscriptionCapacityException.class)
                .hasMessageContaining("300")
                .hasMessageContaining("200");
    }

    @Test
    void changeSubscription_updatesSessionAndAllEnrollmentLicenseKeys() {
        UUID newSubscriptionId = UUID.randomUUID();
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 500);
        SubscriptionView replacement = subscription(newSubscriptionId, 500);
        ExamRegistration first = enrollment(session, "old-license");
        ExamRegistration second = enrollment(session, "old-license");
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));
        when(billingService.lockSubscriptions(any(), eq(tenantId)))
                .thenReturn(List.of(subscription(subscriptionId, 500), replacement));
        when(registrationRepository.countBySessionIdAndStatus(session.getId(), AudienceMemberStatus.ENROLLED)).thenReturn(2L);
        when(registrationRepository.findBySessionIdAndStatus(session.getId(), AudienceMemberStatus.ENROLLED)).thenReturn(List.of(first, second));

        SessionResponse response = service.changeSubscription(session.getPublicId(),
                new ChangeSubscriptionRequest(newSubscriptionId), hostAdmin);

        assertThat(response.subscriptionPublicId()).isEqualTo(newSubscriptionId);
        assertThat(session.getLicenseKey()).isEqualTo(replacement.licenseKey());
        assertThat(session.getCapacity()).isEqualTo(500);
        assertThat(first.getLicenseKey()).isEqualTo(replacement.licenseKey());
        assertThat(second.getLicenseKey()).isEqualTo(replacement.licenseKey());
        verify(sessionRepository).flush();
    }

    @Test
    void changeSubscription_requestsSubscriptionLocksInPublicIdOrder() {
        UUID newSubscriptionId = UUID.randomUUID();
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        SubscriptionView replacement = subscription(newSubscriptionId, 200);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));
        when(billingService.lockSubscriptions(any(), eq(tenantId)))
                .thenReturn(List.of(subscription(subscriptionId, 200), replacement));
        when(registrationRepository.countBySessionIdAndStatus(session.getId(), AudienceMemberStatus.ENROLLED)).thenReturn(0L);
        when(sessionRepository.findFirstOverlapping(any(), any(), any(), any())).thenReturn(Optional.empty());

        service.changeSubscription(session.getPublicId(), new ChangeSubscriptionRequest(newSubscriptionId), hostAdmin);

        var captor = ArgumentCaptor.forClass(List.class);
        verify(billingService).lockSubscriptions(captor.capture(), eq(tenantId));
        @SuppressWarnings("unchecked")
        List<UUID> requestedOrder = (List<UUID>) captor.getValue();
        assertThat(requestedOrder).isSortedAccordingTo(Comparator.naturalOrder());
    }

    @Test
    void cancelScheduledSessionsBySubscription_cancelsOnlyScheduledAndPublishesNeutralEvent() {
        ExamSession scheduled = existingSession(SessionStatus.SCHEDULED, 100);
        ExamSession open = existingSession(SessionStatus.OPEN, 100);
        ExamRegistration enrollment = enrollment(scheduled, scheduled.getLicenseKey());
        when(sessionRepository.findBySubscriptionIdAndStatus(subscriptionId, SessionStatus.SCHEDULED))
                .thenReturn(List.of(scheduled));

        service.cancelScheduledSessionsBySubscription(subscriptionId);

        assertThat(scheduled.getStatus()).isEqualTo(SessionStatus.CANCELLED);
        assertThat(open.getStatus()).isEqualTo(SessionStatus.OPEN);
        var captor = ArgumentCaptor.forClass(SessionCancelledEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().sessionPublicId()).isEqualTo(scheduled.getPublicId());
        assertThat(captor.getValue().tenantId()).isEqualTo(scheduled.getTenantId());
        assertThat(captor.getValue().sessionName()).isEqualTo(scheduled.getName());
    }

    // ------------------------------------------------------------------
    // patchPolicy
    // ------------------------------------------------------------------

    @Test
    void patchPolicy_updatesLockdownMode_toStrict() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        ExamPolicyResponse response = service.patchPolicy(session.getPublicId(),
                new PatchExamPolicyRequest(null, null, null, null, null, LockdownMode.STRICT),
                hostAdmin);

        assertThat(response.lockdownMode()).isEqualTo("STRICT");
    }

    @Test
    void patchPolicy_doesNotChangeLockdownMode_whenRequestLockdownModeIsNull() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        session.getPolicy().setLockdownMode(LockdownMode.STRICT);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        ExamPolicyResponse response = service.patchPolicy(session.getPublicId(),
                new PatchExamPolicyRequest(ReplayPolicyType.LIMITED, 1, null, null, null, null),
                hostAdmin);

        assertThat(response.lockdownMode()).isEqualTo("STRICT");
    }

    @Test
    void patchPolicy_officialStandard_isRejected() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        session.setExamMode(ExamMode.OFFICIAL_EXAM);
        session.setPolicy(ExamPolicy.realExamDefault());
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.patchPolicy(session.getPublicId(),
                new PatchExamPolicyRequest(null, null, null, null, null, LockdownMode.STANDARD), hostAdmin))
                .isInstanceOf(com.pte.session.internal.exception.draft.InvalidLockdownModeException.class);
    }

    @Test
    void patchPolicy_officialNonStrict_isRejected() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        session.setExamMode(ExamMode.OFFICIAL_EXAM);
        session.setPolicy(ExamPolicy.realExamDefault());
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.patchPolicy(session.getPublicId(),
                new PatchExamPolicyRequest(null, null, null, null, null, LockdownMode.NONE), hostAdmin))
                .isInstanceOf(com.pte.session.internal.exception.draft.InvalidLockdownModeException.class);
    }

    @Test
    void patchPolicy_isRejected_whenScheduledWindowHasAlreadyStarted() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        session.setOpensAt(com.pte.TestClocks.fixed().instant().minusSeconds(1));
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.patchPolicy(session.getPublicId(),
                new PatchExamPolicyRequest(null, null, true, null, null, null), hostAdmin))
                .isInstanceOf(PolicyLockedException.class);
    }

    @Test
    void toPolicy_emitsLockdownModeAsUppercaseString() {
        ExamPolicy policy = ExamPolicy.realExamDefault();

        ExamPolicyResponse response = SessionMapper.toPolicy(policy);

        assertThat(response.lockdownMode()).isEqualTo("STRICT");
        assertThat(response.lockdownMode()).matches("^[A-Z_]+$");
    }

    @Test
    void toPolicy_throwsOnIncompletePolicy_notSilentFallback() {
        ExamPolicy incomplete = new ExamPolicy();

        assertThatThrownBy(() -> SessionMapper.toPolicy(incomplete))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("incomplete");
    }

    @Test
    void toPolicy_legacyNullLockdown_resolvesFromExamMode() {
        ExamPolicy legacy = ExamPolicy.mockTestDefault();
        legacy.setLockdownMode(null);
        ExamPolicy official = ExamPolicy.realExamDefault();
        official.setLockdownMode(null);

        assertThat(SessionMapper.toPolicy(legacy, null, true).lockdownMode()).isEqualTo("STANDARD");
        assertThat(SessionMapper.toPolicy(official, ExamMode.OFFICIAL_EXAM, true).lockdownMode()).isEqualTo("STRICT");
    }

    @Test
    void closeLocksOwnedSessionRowBeforeEstablishingAttemptCutoff() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        service.close(session.getPublicId(), hostAdmin);

        assertThat(session.getStatus()).isEqualTo(SessionStatus.CLOSED);
        verify(sessionRepository).findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId);
    }

    @Test
    void closePublishesTheClosedEventSoAttemptsStillInProgressAreSettledInTheSameTransaction() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        service.close(session.getPublicId(), hostAdmin);

        verify(eventPublisher).publishEvent(new SessionClosedEvent(session.getPublicId(), tenantId));
    }

    @Test
    void openingEarlyMovesTheStartToNowSoStudentsCanEnter() {
        Instant now = com.pte.TestClocks.fixed().instant();
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        Instant closesAt = session.getClosesAt();
        stubOpen(session);

        service.open(session.getPublicId(), hostAdmin);

        assertThat(session.getStatus()).isEqualTo(SessionStatus.OPEN);
        assertThat(session.getOpensAt()).isEqualTo(now);
        assertThat(session.getClosesAt()).isEqualTo(closesAt);
        verify(sessionRepository).findFirstOverlapping(subscriptionId, now, closesAt, session.getPublicId());
    }

    @Test
    void openingEarlyIsRejectedWhenTheLongerWindowOverlapsAnotherExam() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        Instant opensAt = session.getOpensAt();
        stubOpen(session);
        when(sessionRepository.findFirstOverlapping(subscriptionId, com.pte.TestClocks.fixed().instant(),
                session.getClosesAt(), session.getPublicId()))
                .thenReturn(Optional.of(existingSession(SessionStatus.OPEN, 100)));

        assertThatThrownBy(() -> service.open(session.getPublicId(), hostAdmin))
                .isInstanceOf(SessionTimeConflictException.class);

        assertThat(session.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(session.getOpensAt()).isEqualTo(opensAt);
    }

    @Test
    void openingAfterTheStartKeepsTheSchedule() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        Instant opensAt = com.pte.TestClocks.fixed().instant().minusSeconds(30);
        session.setOpensAt(opensAt);
        stubOpen(session);

        service.open(session.getPublicId(), hostAdmin);

        assertThat(session.getOpensAt()).isEqualTo(opensAt);
    }

    @Test
    void closingEarlyMovesTheEndToNow() {
        Instant now = com.pte.TestClocks.fixed().instant();
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        session.setOpensAt(now.minusSeconds(600));
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        service.close(session.getPublicId(), hostAdmin);

        assertThat(session.getClosesAt()).isEqualTo(now);
    }

    @Test
    void closingBeforeTheScheduledStartKeepsTheWindowInOrder() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        Instant closesAt = session.getClosesAt();
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        service.close(session.getPublicId(), hostAdmin);

        assertThat(session.getClosesAt()).isEqualTo(closesAt);
    }

    private void stubOpen(ExamSession session) {
        when(sessionRepository.findByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));
        when(billingService.lockSubscriptions(List.of(subscriptionId), tenantId))
                .thenReturn(List.of(subscription(subscriptionId, 200)));
    }

    @Test
    void closeRejectsEveryNonOpenStatus() {
        ExamSession session = existingSession(SessionStatus.DRAFT, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        for (SessionStatus status : List.of(SessionStatus.DRAFT, SessionStatus.READY,
                SessionStatus.SCHEDULED, SessionStatus.CLOSED, SessionStatus.CANCELLED)) {
            session.setStatus(status);
            assertThatThrownBy(() -> service.close(session.getPublicId(), hostAdmin))
                    .isInstanceOf(SessionNotOpenToCloseException.class);
        }
    }

    @Test
    void attemptMutationLockRejectsClosedSession() {
        ExamSession session = existingSession(SessionStatus.CLOSED, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.lockOpenForAttemptOperation(session.getPublicId(), tenantId))
                .isInstanceOf(SessionClosedException.class);
    }

    @Test
    void attemptMutationLockRejectsSessionNotYetOpened() {
        ExamSession session = existingSession(SessionStatus.SCHEDULED, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.lockOpenForAttemptOperation(session.getPublicId(), tenantId))
                .isInstanceOf(SessionNotStartedException.class);
    }

    @Test
    void attemptMutationLockRejectsUnknownSession() {
        UUID publicId = UUID.randomUUID();
        when(sessionRepository.findWithLockByPublicIdAndTenantId(publicId, tenantId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.lockOpenForAttemptOperation(publicId, tenantId))
                .isInstanceOf(NotEntitledException.class);
    }

    @Test
    void reportPublicationLockRequiresClosedSession() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.lockClosedForReportPublication(session.getPublicId(), tenantId))
                .isInstanceOf(SessionNotClosedForReportPublicationException.class);
    }

    @Test
    void examinerAssignmentLockRejectsEveryNonClosedStatus() {
        ExamSession session = existingSession(SessionStatus.OPEN, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        for (SessionStatus status : List.of(SessionStatus.DRAFT, SessionStatus.READY,
                SessionStatus.SCHEDULED, SessionStatus.OPEN, SessionStatus.CANCELLED)) {
            session.setStatus(status);
            assertThatThrownBy(() -> service.lockForExaminerAssignment(session.getPublicId(), tenantId))
                    .isInstanceOf(SessionNotClosedForExaminerAssignmentException.class);
        }
    }

    @Test
    void examinerAssignmentLockAllowsClosedSession() {
        ExamSession session = existingSession(SessionStatus.CLOSED, 100);
        when(sessionRepository.findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId))
                .thenReturn(Optional.of(session));

        service.lockForExaminerAssignment(session.getPublicId(), tenantId);

        verify(sessionRepository).findWithLockByPublicIdAndTenantId(session.getPublicId(), tenantId);
    }

    // ------------------------------------------------------------------
    // fixtures
    // ------------------------------------------------------------------

    private void stubActiveSubscription(int maxCapacity) {
        when(billingService.getSchedulableSubscription(subscriptionId, tenantId))
                .thenReturn(Optional.of(subscription(maxCapacity)));
    }

    private SubscriptionView subscription(int maxCapacity) {
        return subscription(com.pte.TestClocks.fixed().instant().minusSeconds(60), com.pte.TestClocks.fixed().instant().plusSeconds(7200), maxCapacity);
    }

    private SubscriptionView subscription(UUID id, int maxCapacity) {
        return new SubscriptionView(id, tenantId, UUID.randomUUID(), "LIC-" + id, com.pte.TestClocks.fixed().instant().minusSeconds(60),
                com.pte.TestClocks.fixed().instant().plusSeconds(7200), maxCapacity, SubscriptionStatus.ACTIVE,
                ActivationSource.LICENSE_CODE);
    }

    private SubscriptionView subscription(Instant startsAt, Instant expiresAt, int maxCapacity) {
        return new SubscriptionView(subscriptionId, tenantId, UUID.randomUUID(), "LIC-" + licenseKeyId,
                startsAt, expiresAt, maxCapacity, SubscriptionStatus.ACTIVE, ActivationSource.LICENSE_CODE);
    }

    private CreateSessionRequest request(int capacity, Window window) {
        return request(subscriptionId, capacity, window);
    }

    private CreateSessionRequest request(UUID requestedSubscriptionId, int capacity, Window window) {
        return new CreateSessionRequest("Session", requestedSubscriptionId, Set.of("SPEAKING"),
                window.opensAt(), window.closesAt(), ExamMode.OFFICIAL_EXAM, null, capacity);
    }

    private Window futureWindow() {
        Instant opensAt = com.pte.TestClocks.fixed().instant().plusSeconds(3600);
        return new Window(opensAt, opensAt.plusSeconds(1800));
    }

    private ExamSession existingSession(SessionStatus status, int capacity) {
        ExamSession session = new ExamSession();
        session.setId(1L);
        session.setPublicId(UUID.randomUUID());
        session.setTenantId(tenantId);
        session.setSubscriptionId(subscriptionId);
        session.setLicenseKey("LIC-" + licenseKeyId);
        session.setName("Test Session");
        session.setExamVersionPublicId(UUID.randomUUID());
        session.setOpensAt(com.pte.TestClocks.fixed().instant().plusSeconds(3600));
        session.setClosesAt(com.pte.TestClocks.fixed().instant().plusSeconds(7200));
        session.setCapacity(capacity);
        session.setStatus(status);
        session.setPolicy(ExamPolicy.realExamDefault());
        return session;
    }

    private ExamRegistration enrollment(ExamSession session, String licenseKey) {
        ExamRegistration enrollment = new ExamRegistration();
        enrollment.setStatus(AudienceMemberStatus.ENROLLED);
        enrollment.setSession(session);
        enrollment.setStudentPublicId(UUID.randomUUID());
        enrollment.setTenantId(tenantId);
        enrollment.setLicenseKey(licenseKey);
        return enrollment;
    }

    private record Window(Instant opensAt, Instant closesAt) {
    }
}
