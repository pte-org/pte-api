package com.pte.session;

import com.pte.session.internal.repository.ExamRegistrationRepository;
import com.pte.shared.StudentPhotoUsagePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Session side of {@link StudentPhotoUsagePort}: a photo is in use while its student sits in an unfinished exam. */
@Service
public class SessionStudentPhotoUsageService implements StudentPhotoUsagePort {

    private final ExamRegistrationRepository registrations;

    public SessionStudentPhotoUsageService(ExamRegistrationRepository registrations) {
        this.registrations = registrations;
    }

    @Transactional(readOnly = true)
    @Override
    public boolean isInUnfinishedSession(UUID studentPublicId, UUID tenantId) {
        return studentPublicId != null && tenantId != null
                && registrations.existsInUnfinishedSession(studentPublicId, tenantId);
    }
}
