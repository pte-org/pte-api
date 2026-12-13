package com.pte.identity.internal.service;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.identity.internal.dto.response.UserResponse;
import com.pte.identity.internal.exception.ForbiddenUserManagementException;
import com.pte.identity.internal.exception.student.StudentPhotoInUseException;
import com.pte.identity.internal.exception.student.StudentPhotoNotForUserException;
import com.pte.identity.internal.mapper.UserMapper;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.media.MediaService;
import com.pte.shared.StudentPhotoUsagePort;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * The reference photo of a student, which a proctor compares by eye at check-in. Only the host of the student's own
 * organization may set or remove it. A replaced or removed file is deleted at Cloudinary only after the change has
 * committed, so a rolled-back change never loses a photo that is still in use.
 */
@Service
public class StudentPhotoService {

    private static final Logger LOG = LoggerFactory.getLogger(StudentPhotoService.class);

    private final UserRepository userRepository;
    private final OrganizationMemberDirectory memberDirectory;
    private final MediaService mediaService;
    private final AuditLogService auditLogService;
    private final StudentPhotoUsagePort photoUsage;

    public StudentPhotoService(UserRepository userRepository, OrganizationMemberDirectory memberDirectory,
            MediaService mediaService, AuditLogService auditLogService, StudentPhotoUsagePort photoUsage) {
        this.userRepository = userRepository;
        this.memberDirectory = memberDirectory;
        this.mediaService = mediaService;
        this.auditLogService = auditLogService;
        this.photoUsage = photoUsage;
    }

    /** Binds an uploaded photo to the student, replacing (and later deleting) the previous one. */
    @Transactional
    public UserResponse setPhoto(UUID studentPublicId, UUID mediaPublicId, CurrentUser caller) {
        User student = requireStudent(studentPublicId, caller);
        UUID tenantId = caller.tenantId();
        mediaService.validateStudentPhoto(mediaPublicId, tenantId);
        UUID previous = student.getPhotoMediaPublicId();
        if (mediaPublicId.equals(previous)) {
            return UserMapper.toResponse(student);
        }
        student.setPhotoMediaPublicId(mediaPublicId);
        userRepository.saveAndFlush(student);
        auditLogService.record(caller, IdentityConstants.USER_AGGREGATE, studentPublicId.toString(),
                IdentityConstants.USER_PHOTO_SET, IdentityConstants.USER_PHOTO_SET_SUMMARY);
        deleteAfterCommit(previous, tenantId);
        return UserMapper.toResponse(student);
    }

    /** Clears the student's photo; removing a photo that is not there is a no-op. */
    @Transactional
    public UserResponse removePhoto(UUID studentPublicId, CurrentUser caller) {
        User student = requireStudent(studentPublicId, caller);
        UUID previous = student.getPhotoMediaPublicId();
        if (previous == null) {
            return UserMapper.toResponse(student);
        }
        // Removal (not replacement) would leave the student unable to be checked in, so it waits for the exam.
        if (photoUsage.isInUnfinishedSession(studentPublicId, caller.tenantId())) {
            throw new StudentPhotoInUseException();
        }
        student.setPhotoMediaPublicId(null);
        userRepository.saveAndFlush(student);
        auditLogService.record(caller, IdentityConstants.USER_AGGREGATE, studentPublicId.toString(),
                IdentityConstants.USER_PHOTO_REMOVED, IdentityConstants.USER_PHOTO_REMOVED_SUMMARY);
        deleteAfterCommit(previous, caller.tenantId());
        return UserMapper.toResponse(student);
    }

    private User requireStudent(UUID studentPublicId, CurrentUser caller) {
        if (caller == null || caller.tenantId() == null || !caller.hasRole(Role.HOST_ADMIN.name())) {
            throw new ForbiddenUserManagementException();
        }
        User user = memberDirectory.requireMemberForUpdate(caller.tenantId(), studentPublicId);
        if (!user.hasRole(Role.STUDENT)) {
            throw new StudentPhotoNotForUserException();
        }
        return user;
    }

    private void deleteAfterCommit(UUID mediaPublicId, UUID tenantId) {
        if (mediaPublicId == null) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mediaService.deleteStudentPhoto(mediaPublicId, tenantId);
                } catch (RuntimeException failure) {
                    LOG.warn("Old student photo was not removed: errorType={}", failure.getClass().getSimpleName());
                }
            }
        });
    }
}
