package com.pte.session.internal.repository;

import com.pte.session.domain.ExamRegistration;
import com.pte.session.domain.ExamSession;
import com.pte.session.domain.enums.AudienceMemberStatus;
import com.pte.session.domain.enums.SessionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ExamRegistrationPhotoUsageTest {

    @Autowired
    private ExamRegistrationRepository registrationRepository;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @ParameterizedTest
    @EnumSource(SessionStatus.class)
    void onlyUnfinishedSessionsKeepAStudentPhotoInUse(SessionStatus status) {
        UUID tenantId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        enroll(saveSession(tenantId, status), tenantId, studentId, AudienceMemberStatus.ENROLLED);

        boolean unfinished = status == SessionStatus.DRAFT || status == SessionStatus.READY
                || status == SessionStatus.SCHEDULED || status == SessionStatus.OPEN;
        assertThat(registrationRepository.existsInUnfinishedSession(studentId, tenantId)).isEqualTo(unfinished);
    }

    @Test
    void excludedRegistrationDoesNotKeepThePhotoInUse() {
        UUID tenantId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        enroll(saveSession(tenantId, SessionStatus.OPEN), tenantId, studentId, AudienceMemberStatus.EXCLUDED);

        assertThat(registrationRepository.existsInUnfinishedSession(studentId, tenantId)).isFalse();
    }

    @Test
    void studentWithoutAnyRegistrationIsNotInUse() {
        assertThat(registrationRepository.existsInUnfinishedSession(UUID.randomUUID(), UUID.randomUUID())).isFalse();
    }

    @Test
    void registrationOfAnotherTenantIsIgnored() {
        UUID ownerTenant = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        enroll(saveSession(ownerTenant, SessionStatus.OPEN), ownerTenant, studentId, AudienceMemberStatus.ENROLLED);

        assertThat(registrationRepository.existsInUnfinishedSession(studentId, UUID.randomUUID())).isFalse();
        assertThat(registrationRepository.existsInUnfinishedSession(studentId, ownerTenant)).isTrue();
    }

    private ExamSession saveSession(UUID tenantId, SessionStatus status) {
        ExamSession session = new ExamSession();
        session.setName("Photo usage");
        session.setSessionCode("TST-" + UUID.randomUUID().toString().substring(0, 20));
        session.setTenantId(tenantId);
        session.setSubscriptionId(UUID.randomUUID());
        session.setLicenseKey("LIC-" + UUID.randomUUID());
        session.setOpensAt(Instant.parse("2026-10-17T08:00:00Z"));
        session.setClosesAt(Instant.parse("2026-10-17T10:00:00Z"));
        session.setStatus(status);
        session.setCapacity(10);
        return sessionRepository.saveAndFlush(session);
    }

    private void enroll(ExamSession session, UUID tenantId, UUID studentId, AudienceMemberStatus status) {
        ExamRegistration registration = new ExamRegistration();
        registration.setSession(session);
        registration.setStudentPublicId(studentId);
        registration.setTenantId(tenantId);
        registration.setLicenseKey(session.getLicenseKey());
        registration.setStatus(status);
        registrationRepository.saveAndFlush(registration);
    }
}
