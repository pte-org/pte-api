package com.pte.scoring.internal.repository;

import com.pte.scoring.domain.GradingIssue;
import com.pte.scoring.domain.enums.ExaminerGradingIssueStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GradingIssueRepository extends JpaRepository<GradingIssue, Long> {

    List<GradingIssue> findByTenantIdAndAssignmentIdAndDeletedFalseOrderByReportedAtAsc(
            UUID tenantId, Long assignmentId);

    /** Every issue of the given assignments, oldest first; the host's per-session list. */
    List<GradingIssue> findByTenantIdAndAssignmentIdInAndDeletedFalseOrderByReportedAtAsc(
            UUID tenantId, Collection<Long> assignmentIds);

    Optional<GradingIssue> findByTenantIdAndPublicIdAndDeletedFalse(UUID tenantId, UUID publicId);

    boolean existsByTenantIdAndAssignmentIdAndAnswerPublicIdAndStatusAndDeletedFalse(
            UUID tenantId, Long assignmentId, UUID answerPublicId, ExaminerGradingIssueStatus status);

    boolean existsByTenantIdAndAssignmentIdAndStatusAndDeletedFalse(
            UUID tenantId, Long assignmentId, ExaminerGradingIssueStatus status);

}
