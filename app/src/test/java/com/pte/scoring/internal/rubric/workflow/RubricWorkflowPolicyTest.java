package com.pte.scoring.internal.rubric.workflow;

import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityRoles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.assertRubricVersionError;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.defaultsJson;
import static org.assertj.core.api.Assertions.assertThatCode;

/** FR-04: nobody, admin included, may approve a rubric version they authored, in any status. */
class RubricWorkflowPolicyTest {

    private static ScoringRubricVersion candidate(RubricVersionStatus status, UUID author) {
        ScoringRubricVersion version = ScoringRubricVersion.draft(1, defaultsJson(), RubricConstants.CATALOG_VERSION,
                author);
        version.setPublicId(UUID.randomUUID());
        ReflectionTestUtils.setField(version, "status", status);
        return version;
    }

    private static CurrentUser caller(UUID id, String role) {
        return new CurrentUser(id, null, List.of(role));
    }

    @ParameterizedTest
    @EnumSource(value = RubricVersionStatus.class, names = {"DRAFT", "PENDING"})
    void managerCannotReviewOwnVersionInAnyStatus(RubricVersionStatus status) {
        UUID id = UUID.randomUUID();

        assertRubricVersionError(() -> RubricWorkflowPolicy.reviewer(caller(id, SecurityRoles.ACADEMIC_MANAGER),
                candidate(status, id)), HttpStatus.FORBIDDEN, RubricConstants.RUBRIC_SELF_APPROVAL_FORBIDDEN);
    }

    @ParameterizedTest
    @EnumSource(value = RubricVersionStatus.class, names = {"DRAFT", "PENDING"})
    void adminCannotReviewOwnVersionInAnyStatus(RubricVersionStatus status) {
        UUID id = UUID.randomUUID();

        assertRubricVersionError(() -> RubricWorkflowPolicy.reviewer(caller(id, SecurityRoles.PLATFORM_ADMIN),
                candidate(status, id)), HttpStatus.FORBIDDEN, RubricConstants.RUBRIC_SELF_APPROVAL_FORBIDDEN);
    }

    @Test
    void managerAndAdminCanReviewAPendingVersionAuthoredBySomeoneElse() {
        ScoringRubricVersion pending = candidate(RubricVersionStatus.PENDING, UUID.randomUUID());

        assertThatCode(() -> RubricWorkflowPolicy.reviewer(
                caller(UUID.randomUUID(), SecurityRoles.ACADEMIC_MANAGER), pending)).doesNotThrowAnyException();
        assertThatCode(() -> RubricWorkflowPolicy.reviewer(
                caller(UUID.randomUUID(), SecurityRoles.PLATFORM_ADMIN), pending)).doesNotThrowAnyException();
    }

    @Test
    void versionWithoutAuthor_canBeReviewedByManagerAndAdmin() {
        ScoringRubricVersion legacy = candidate(RubricVersionStatus.PENDING, null);

        assertThatCode(() -> RubricWorkflowPolicy.reviewer(
                caller(UUID.randomUUID(), SecurityRoles.ACADEMIC_MANAGER), legacy)).doesNotThrowAnyException();
        assertThatCode(() -> RubricWorkflowPolicy.reviewer(
                caller(UUID.randomUUID(), SecurityRoles.PLATFORM_ADMIN), legacy)).doesNotThrowAnyException();
    }
}
