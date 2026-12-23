package com.pte.scoring.dto.response;

import com.pte.scoring.domain.enums.ExaminerGradingIssueStatus;
import com.pte.scoring.domain.enums.ExaminerGradingIssueType;
import java.time.Instant;
import java.util.UUID;

/**
 * One grading issue of a session, as the host sees it. {@code questionNumber} is the answer's position in the
 * attempt as the examiner sees it (1-based), or {@code null} when the issue names no answer.
 */
public record HostGradingIssueResponse(
        UUID issuePublicId,
        UUID attemptPublicId,
        UUID answerPublicId,
        UUID studentPublicId,
        String studentName,
        Integer questionNumber,
        UUID examinerPublicId,
        ExaminerGradingIssueType type,
        String description,
        ExaminerGradingIssueStatus status,
        Instant reportedAt,
        Instant resolvedAt,
        String resolution
) {}
