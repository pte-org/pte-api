package com.pte.session.internal.service.audience;

import com.pte.enrollment.EnrollmentModuleService;
import com.pte.identity.IdentityService;
import com.pte.session.domain.ExamRegistration;
import com.pte.session.domain.ExamSession;
import com.pte.session.domain.ExamSessionAudienceSource;
import com.pte.session.domain.enums.AudienceDecisionReason;
import com.pte.session.domain.enums.AudienceMemberStatus;
import com.pte.session.domain.enums.AudienceSourceType;
import com.pte.session.domain.enums.ReusePolicy;
import com.pte.session.domain.enums.SessionStatus;
import com.pte.session.internal.dto.response.audience.AudienceMemberResponse;
import com.pte.session.internal.dto.response.audience.AudiencePreviewResponse;
import com.pte.session.internal.repository.ExamRegistrationRepository;
import com.pte.session.internal.repository.ExamSessionAudienceSourceRepository;
import com.pte.shared.StartedAttemptLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A student without a reference photo is left out of the audience with {@code MISSING_PHOTO}. */
class AudienceMissingPhotoTest {

    private final ExamSessionAudienceSourceRepository sources = mock(ExamSessionAudienceSourceRepository.class);
    private final ExamRegistrationRepository registrations = mock(ExamRegistrationRepository.class);
    private final IdentityService identity = mock(IdentityService.class);
    private final AudienceResolver resolver = new AudienceResolver(sources, registrations,
            mock(EnrollmentModuleService.class), identity, mock(StartedAttemptLookup.class));
    private final UUID tenant = UUID.randomUUID();
    private ExamSession exam;

    @BeforeEach
    void setUp() {
        exam = new ExamSession();
        exam.setId(1L);
        exam.setTenantId(tenant);
        exam.setPublicId(UUID.randomUUID());
        exam.setCapacity(2);
        exam.setReusePolicy(ReusePolicy.BLOCK_ON_SCHEDULE_OVERLAP);
        exam.setOpensAt(Instant.parse("2026-10-17T09:00:00Z"));
        exam.setClosesAt(Instant.parse("2026-10-17T11:00:00Z"));
    }

    @Test
    void aStudentWithoutAPhotoIsExcludedAndDoesNotTakeASeat() {
        UUID withPhoto = UUID.randomUUID();
        UUID withoutPhoto = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        audienceOf(withoutPhoto, withPhoto, other);
        when(identity.findStudentPublicIdsWithPhoto(eq(tenant), any())).thenReturn(Set.of(withPhoto, other));

        AudiencePreviewResponse audience = resolver.resolve(exam, false);

        assertThat(member(audience, withoutPhoto).status()).isEqualTo(AudienceMemberStatus.EXCLUDED);
        assertThat(member(audience, withoutPhoto).reason()).isEqualTo(AudienceDecisionReason.MISSING_PHOTO);
        assertThat(member(audience, withPhoto).status()).isEqualTo(AudienceMemberStatus.ELIGIBLE);
        assertThat(audience.eligibleCount()).isEqualTo(2);
        assertThat(audience.excludedCount()).isEqualTo(1);
        // Two seats, two photographed students: the photo-less one must not push anyone out on capacity.
        assertThat(audience.capacityReady()).isTrue();
        assertThat(audience.blockedCount()).isZero();
    }

    @Test
    void photosAreLookedUpOnceForTheWholeAudience() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        audienceOf(a, b);
        when(identity.findStudentPublicIdsWithPhoto(eq(tenant), any())).thenReturn(Set.of(a, b));

        resolver.resolve(exam, false);

        verify(identity, times(1)).findStudentPublicIdsWithPhoto(eq(tenant), any());
    }

    @Test
    void aStudentAlreadyLeftOutForAnotherReasonKeepsThatReason() {
        UUID student = UUID.randomUUID();
        audienceOf(student);
        ExamSession prior = new ExamSession();
        prior.setPublicId(UUID.randomUUID());
        prior.setStatus(SessionStatus.SCHEDULED);
        prior.setName("Earlier exam");
        prior.setOpensAt(Instant.parse("2026-10-17T08:00:00Z"));
        prior.setClosesAt(Instant.parse("2026-10-17T10:00:00Z"));
        ExamRegistration enrolled = new ExamRegistration();
        enrolled.setStudentPublicId(student);
        enrolled.setSession(prior);
        when(registrations.findEnrollmentsOfStudents(tenant, List.of(student))).thenReturn(List.of(enrolled));
        when(identity.findStudentPublicIdsWithPhoto(eq(tenant), any())).thenReturn(Set.of());

        AudiencePreviewResponse audience = resolver.resolve(exam, false);

        assertThat(member(audience, student).reason()).isEqualTo(AudienceDecisionReason.SCHEDULE_OVERLAP);
    }

    private void audienceOf(UUID... students) {
        List<ExamSessionAudienceSource> list = java.util.Arrays.stream(students).map(student -> {
            ExamSessionAudienceSource source = new ExamSessionAudienceSource();
            source.setSourceType(AudienceSourceType.STUDENT);
            source.setSourcePublicId(student);
            return source;
        }).toList();
        when(sources.findBySessionIdOrderByCreatedAtAsc(1L)).thenReturn(list);
    }

    private static AudienceMemberResponse member(AudiencePreviewResponse audience, UUID student) {
        return audience.members().stream().filter(m -> m.studentPublicId().equals(student)).findFirst().orElseThrow();
    }
}
