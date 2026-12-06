package com.pte.shared.security;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityPolicyTest {

    private CurrentUser user(UUID tenantId, String role) {
        return new CurrentUser(UUID.randomUUID(), tenantId, List.of(role));
    }

    @Test
    void platformAdmin_hasEveryPlatformCapability() {
        CurrentUser admin = user(null, SecurityRoles.PLATFORM_ADMIN);

        assertThat(SecurityPolicy.hasCapability(admin, SecurityCapability.ROLE_MANAGE)).isTrue();
        assertThat(SecurityPolicy.hasCapability(admin, SecurityCapability.SECURITY_CONFIGURE)).isTrue();
        assertThat(SecurityPolicy.hasCapability(admin, SecurityCapability.ACADEMIC_PUBLISH)).isTrue();
    }

    @Test
    void platformManager_cannotManageRolesOrPublishAcademicContent() {
        CurrentUser manager = user(null, SecurityRoles.PLATFORM_MANAGER);

        assertThat(SecurityPolicy.hasCapability(manager, SecurityCapability.PLATFORM_OPERATIONS)).isTrue();
        assertThat(SecurityPolicy.hasCapability(manager, SecurityCapability.ROLE_MANAGE)).isFalse();
        assertThat(SecurityPolicy.hasCapability(manager, SecurityCapability.ACADEMIC_PUBLISH)).isFalse();
    }

    @Test
    void academicBundles_keepDraftAndGovernanceBoundariesSeparate() {
        CurrentUser staff = user(null, SecurityRoles.ACADEMIC_STAFF);
        CurrentUser manager = user(null, SecurityRoles.ACADEMIC_MANAGER);

        assertThat(SecurityPolicy.hasCapability(staff, SecurityCapability.ACADEMIC_DRAFT_WRITE)).isTrue();
        assertThat(SecurityPolicy.hasCapability(staff, SecurityCapability.ACADEMIC_APPROVE)).isFalse();
        assertThat(SecurityPolicy.hasCapability(manager, SecurityCapability.ACADEMIC_APPROVE)).isTrue();
        assertThat(SecurityPolicy.hasCapability(manager, SecurityCapability.ACADEMIC_PUBLISH)).isTrue();
    }

    @Test
    void invalidMixedScopePrincipal_failsClosed() {
        CurrentUser mixed = new CurrentUser(UUID.randomUUID(), UUID.randomUUID(),
                List.of(SecurityRoles.PLATFORM_MANAGER, SecurityRoles.HOST_ADMIN));

        assertThat(SecurityPolicy.hasCapability(mixed, SecurityCapability.PLATFORM_OPERATIONS)).isFalse();
        assertThat(SecurityPolicy.hasCapability(mixed, SecurityCapability.ROLE_MANAGE)).isFalse();
    }

    @Test
    void academicDraftAndGovernanceUseOwnershipAndSeparationOfDuties() {
        UUID staffId = UUID.randomUUID();
        UUID managerId = UUID.randomUUID();
        CurrentUser staff = new CurrentUser(staffId, null, List.of(SecurityRoles.ACADEMIC_STAFF));
        CurrentUser manager = new CurrentUser(managerId, null, List.of(SecurityRoles.ACADEMIC_MANAGER));
        CurrentUser admin = user(null, SecurityRoles.PLATFORM_ADMIN);

        assertThat(SecurityPolicy.canCreateAcademicDraft(staff)).isTrue();
        assertThat(SecurityPolicy.canModifyAcademicDraft(staff, staffId)).isTrue();
        assertThat(SecurityPolicy.canModifyAcademicDraft(staff, managerId)).isFalse();
        assertThat(SecurityPolicy.canReviewAcademic(manager, staffId)).isTrue();
        assertThat(SecurityPolicy.canReviewAcademic(manager, managerId)).isFalse();
        // FR-04 (phase 01, red-team H3): legacy ownerless rows have nobody to self-approve, so a manager may review.
        assertThat(SecurityPolicy.canReviewAcademic(manager, null)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(manager, staffId)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(admin, null)).isTrue();
    }

    @Test
    void platformAdminAuthor_mayReviewAndPublishOwnAcademicItem() {
        UUID adminId = UUID.randomUUID();
        CurrentUser admin = new CurrentUser(adminId, null, List.of(SecurityRoles.PLATFORM_ADMIN));

        assertThat(SecurityPolicy.canReviewAcademic(admin, adminId)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(admin, adminId)).isTrue();
    }

    @Test
    void academicManagerAuthor_stillCannotReviewOrPublishOwnAcademicItem() {
        UUID managerId = UUID.randomUUID();
        CurrentUser manager = new CurrentUser(managerId, null, List.of(SecurityRoles.ACADEMIC_MANAGER));

        assertThat(SecurityPolicy.canReviewAcademic(manager, managerId)).isFalse();
        assertThat(SecurityPolicy.canPublishAcademic(manager, managerId)).isFalse();
    }

    @Test
    void platformAdmin_canReviewAndPublishSomeoneElsesItem() {
        CurrentUser admin = user(null, SecurityRoles.PLATFORM_ADMIN);
        UUID otherAuthor = UUID.randomUUID();

        assertThat(SecurityPolicy.canReviewAcademic(admin, otherAuthor)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(admin, otherAuthor)).isTrue();
    }

    @Test
    void legacyItemWithoutAuthor_isReviewableAndPublishableByManagerAndAdmin() {
        CurrentUser manager = user(null, SecurityRoles.ACADEMIC_MANAGER);
        CurrentUser admin = user(null, SecurityRoles.PLATFORM_ADMIN);

        assertThat(SecurityPolicy.canReviewAcademic(manager, null)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(manager, null)).isTrue();
        assertThat(SecurityPolicy.canReviewAcademic(admin, null)).isTrue();
        assertThat(SecurityPolicy.canPublishAcademic(admin, null)).isTrue();
    }

    @Test
    void publishedItemArchive_letsAdminArchiveOwnButManagerOnlyOthers() {
        UUID ownId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        CurrentUser admin = new CurrentUser(ownId, null, List.of(SecurityRoles.PLATFORM_ADMIN));
        CurrentUser manager = new CurrentUser(ownId, null, List.of(SecurityRoles.ACADEMIC_MANAGER));
        CurrentUser staff = new CurrentUser(ownId, null, List.of(SecurityRoles.ACADEMIC_STAFF));

        assertThat(SecurityPolicy.canArchivePublishedAcademic(admin, ownId)).isTrue();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(admin, otherId)).isTrue();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(manager, otherId)).isTrue();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(manager, null)).isTrue();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(manager, ownId)).isFalse();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(staff, null)).isTrue();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(staff, ownId)).isFalse();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(staff, otherId)).isFalse();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(user(null, SecurityRoles.PLATFORM_MANAGER), null))
                .isFalse();
        assertThat(SecurityPolicy.canArchivePublishedAcademic(user(UUID.randomUUID(), SecurityRoles.HOST_ADMIN), null))
                .isFalse();
    }

    @Test
    void legacyItemWithoutAuthor_isStillDeniedToStaffAndOtherRoles() {
        assertThat(SecurityPolicy.canReviewAcademic(user(null, SecurityRoles.ACADEMIC_STAFF), null)).isFalse();
        assertThat(SecurityPolicy.canPublishAcademic(user(null, SecurityRoles.PLATFORM_MANAGER), null)).isFalse();
    }

    @Test
    void aDraftIsSeenOnlyByItsAuthorAndByStaffForOwnerlessOnes() {
        UUID authorId = UUID.randomUUID();
        CurrentUser author = new CurrentUser(authorId, null, List.of(SecurityRoles.ACADEMIC_STAFF));
        CurrentUser otherStaff = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.ACADEMIC_STAFF));
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.ACADEMIC_MANAGER));
        CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.PLATFORM_ADMIN));

        assertThat(SecurityPolicy.canSeeAcademicDraft(author, authorId)).isTrue();
        assertThat(SecurityPolicy.canSeeAcademicDraft(otherStaff, authorId)).isFalse();
        assertThat(SecurityPolicy.canSeeAcademicDraft(manager, authorId)).isFalse();
        assertThat(SecurityPolicy.canSeeAcademicDraft(admin, authorId)).isFalse();
        assertThat(SecurityPolicy.canSeeAcademicDraft(otherStaff, null)).isTrue();
        assertThat(SecurityPolicy.canSeeAcademicDraft(manager, null)).isFalse();
        assertThat(SecurityPolicy.canSeeAcademicDraft(null, authorId)).isFalse();
    }

    @Test
    void workPastItsDraftIsSeenByItsAuthorReviewersAndForOwnerlessItemsEveryone() {
        UUID authorId = UUID.randomUUID();
        CurrentUser author = new CurrentUser(authorId, null, List.of(SecurityRoles.ACADEMIC_STAFF));
        CurrentUser otherStaff = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.ACADEMIC_STAFF));
        CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.ACADEMIC_MANAGER));
        CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of(SecurityRoles.PLATFORM_ADMIN));

        assertThat(SecurityPolicy.canSeeAcademicSubmitted(author, authorId)).isTrue();
        assertThat(SecurityPolicy.canSeeAcademicSubmitted(otherStaff, authorId)).isFalse();
        assertThat(SecurityPolicy.canSeeAcademicSubmitted(manager, authorId)).isTrue();
        assertThat(SecurityPolicy.canSeeAcademicSubmitted(admin, authorId)).isTrue();
        assertThat(SecurityPolicy.canSeeAcademicSubmitted(otherStaff, null)).isTrue();
    }
}
