package com.pte.session.internal.service.draft;

import com.pte.session.domain.ExamRegistration;
import com.pte.session.domain.enums.AudienceDecisionReason;
import com.pte.session.domain.enums.AudienceMemberStatus;
import com.pte.session.dto.response.SlotConflict;
import com.pte.session.internal.dto.response.enrollment.BulkEnrollResponse;
import com.pte.session.internal.exception.audience.ExamAudienceConflictException;
import com.pte.session.internal.exception.audience.ExamAudienceReconciliationException;
import com.pte.session.internal.repository.ExamRegistrationRepository;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Applies the enrollment result of a publish to the exam audience: enrolled Students become ENROLLED, Students
 * skipped for an overlapping exam become EXCLUDED with that exam as the reason. Any Student the enrollment result
 * does not account for exactly once stops the publish.
 */
@Component
public class PublishedAudienceReconciler {

    private final ExamRegistrationRepository registrationRepository;

    public PublishedAudienceReconciler(ExamRegistrationRepository registrationRepository) {
        this.registrationRepository = registrationRepository;
    }

    void reconcile(List<ExamRegistration> audienceMembers,
            BulkEnrollResponse enrollmentResponse, Instant publishedAt) {
        Set<UUID> successfulStudentIds = new LinkedHashSet<>();
        successfulStudentIds.addAll(enrollmentResponse.enrolled());
        successfulStudentIds.addAll(enrollmentResponse.alreadyEnrolled());
        Map<UUID, SlotConflict> conflictsByStudent = enrollmentResponse.skippedByConflict().stream()
                .collect(Collectors.toMap(SlotConflict::studentPublicId, conflict -> conflict,
                        (first, ignored) -> first, LinkedHashMap::new));

        Set<UUID> audienceStudentIds = audienceMembers.stream()
                .map(ExamRegistration::getStudentPublicId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<UUID> unresolvedStudentIds = new ArrayList<>();
        for (UUID studentPublicId : audienceStudentIds) {
            if (successfulStudentIds.contains(studentPublicId) == conflictsByStudent.containsKey(studentPublicId)) {
                unresolvedStudentIds.add(studentPublicId);
            }
        }
        successfulStudentIds.stream()
                .filter(studentPublicId -> !audienceStudentIds.contains(studentPublicId))
                .forEach(unresolvedStudentIds::add);
        conflictsByStudent.keySet().stream()
                .filter(studentPublicId -> !audienceStudentIds.contains(studentPublicId))
                .forEach(unresolvedStudentIds::add);
        if (!unresolvedStudentIds.isEmpty()) {
            throw new ExamAudienceReconciliationException(unresolvedStudentIds.stream().distinct().toList());
        }

        audienceMembers.forEach(member -> {
            UUID studentPublicId = member.getStudentPublicId();
            SlotConflict conflict = conflictsByStudent.get(studentPublicId);
            if (successfulStudentIds.contains(studentPublicId)) {
                member.setStatus(AudienceMemberStatus.ENROLLED);
                member.setReason(null);
                member.setPriorSessionPublicId(null);
                member.setPriorSessionName(null);
                member.setPriorStatus(null);
                member.setPublishedAt(publishedAt);
            } else {
                member.setStatus(AudienceMemberStatus.EXCLUDED);
                member.setReason(AudienceDecisionReason.SCHEDULE_OVERLAP);
                member.setPriorSessionPublicId(conflict.conflictingSessionPublicId());
                member.setPriorSessionName(conflict.conflictingSessionName());
                member.setPriorStatus(null);
                member.setPublishedAt(null);
            }
        });
        registrationRepository.saveAll(audienceMembers);
        if (successfulStudentIds.isEmpty() && !enrollmentResponse.skippedByConflict().isEmpty()) {
            registrationRepository.flush();
            throw new ExamAudienceConflictException(enrollmentResponse.skippedByConflict());
        }
    }
}
