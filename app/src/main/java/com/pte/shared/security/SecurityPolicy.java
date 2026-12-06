package com.pte.shared.security;

/**
 * Deny-by-default capability bundles for the fixed platform role catalog.
 * Resource ownership and lifecycle rules remain in the owning module.
 */
public final class SecurityPolicy {

    private SecurityPolicy() {
    }

    public static boolean hasCapability(CurrentUser caller, SecurityCapability capability) {
        if (caller == null || capability == null || !hasValidScope(caller)) {
            return false;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)) {
            return true;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_MANAGER)) {
            return capability == SecurityCapability.PLATFORM_OPERATIONS;
        }
        if (caller.hasRole(SecurityRoles.ACADEMIC_MANAGER)) {
            return capability == SecurityCapability.ACADEMIC_DRAFT_WRITE
                    || capability == SecurityCapability.ACADEMIC_IMPORT
                    || capability == SecurityCapability.ACADEMIC_REVIEW
                    || capability == SecurityCapability.ACADEMIC_APPROVE
                    || capability == SecurityCapability.ACADEMIC_PUBLISH
                    || capability == SecurityCapability.SCORING_POLICY_MANAGE;
        }
        if (caller.hasRole(SecurityRoles.ACADEMIC_STAFF)) {
            return capability == SecurityCapability.ACADEMIC_DRAFT_WRITE
                    || capability == SecurityCapability.ACADEMIC_IMPORT;
        }
        return false;
    }

    /** Returns true when the principal may start a new academic draft. */
    public static boolean canCreateAcademicDraft(CurrentUser caller) {
        return hasCapability(caller, SecurityCapability.ACADEMIC_DRAFT_WRITE);
    }

    /**
     * Academic drafts are owned by their creator. During the compatibility
     * window, legacy ownerless rows remain editable by academic staff, while
     * review and publish still require a known owner; audit history is not an
     * ownership substitute.
     */
    public static boolean canModifyAcademicDraft(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (!hasValidScope(caller)) {
            return false;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)) {
            return true;
        }
        // The legacy PLATFORM_AUTHOR token canonicalizes to ACADEMIC_STAFF.
        // Keep its authoring compatibility window for ownerless legacy drafts;
        // review and publish still require a known owner below.
        if (authorUserPublicId == null && caller.hasRole(SecurityRoles.ACADEMIC_STAFF)) {
            return hasCapability(caller, SecurityCapability.ACADEMIC_DRAFT_WRITE);
        }
        return authorUserPublicId != null
                && authorUserPublicId.equals(caller.userId())
                && hasCapability(caller, SecurityCapability.ACADEMIC_DRAFT_WRITE);
    }

    /**
     * Academic managers may review another user's owned draft or an ownerless legacy one. A platform admin may review
     * anything, their own work included: there is no higher role to ask for a second signature.
     */
    public static boolean canReviewAcademic(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (!hasValidScope(caller)) {
            return false;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)) {
            return hasCapability(caller, SecurityCapability.ACADEMIC_REVIEW);
        }
        // FR-04: below the platform admin, nobody signs off their own work
        return caller.hasRole(SecurityRoles.ACADEMIC_MANAGER)
                && (authorUserPublicId == null || !authorUserPublicId.equals(caller.userId()))
                && hasCapability(caller, SecurityCapability.ACADEMIC_REVIEW);
    }

    /** Publish/activate uses the same rule as review. */
    public static boolean canPublishAcademic(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (!hasValidScope(caller)) {
            return false;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)) {
            return hasCapability(caller, SecurityCapability.ACADEMIC_PUBLISH);
        }
        // FR-04: below the platform admin, nobody signs off their own work
        return caller.hasRole(SecurityRoles.ACADEMIC_MANAGER)
                && (authorUserPublicId == null || !authorUserPublicId.equals(caller.userId()))
                && hasCapability(caller, SecurityCapability.ACADEMIC_PUBLISH);
    }

    /**
     * Withdrawing a published item, or restoring it as a draft, releases nothing to candidates, so a platform admin
     * may do it even to their own. An academic manager still needs a second person: only another author's or an
     * ownerless item. Academic staff keep the ownerless legacy items.
     */
    public static boolean canArchivePublishedAcademic(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (!hasValidScope(caller)) {
            return false;
        }
        if (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)) {
            return true;
        }
        if (caller.hasRole(SecurityRoles.ACADEMIC_MANAGER)) {
            return authorUserPublicId == null || !authorUserPublicId.equals(caller.userId());
        }
        return authorUserPublicId == null && caller.hasRole(SecurityRoles.ACADEMIC_STAFF);
    }

    /**
     * A draft is private to its author, the platform admin included: nobody else sees it in lists until it is sent for
     * approval. Academic staff also see ownerless legacy drafts, which they may still edit.
     */
    public static boolean canSeeAcademicDraft(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (caller == null) {
            return false;
        }
        if (authorUserPublicId == null) {
            return caller.hasRole(SecurityRoles.ACADEMIC_STAFF);
        }
        return authorUserPublicId.equals(caller.userId());
    }

    /**
     * Work past its draft (waiting for approval, approved, archived or retired) is seen by its author and by those who
     * may review it: the admin and managers. Ownerless items, such as the standard catalog, stay visible to everyone.
     */
    public static boolean canSeeAcademicSubmitted(CurrentUser caller, java.util.UUID authorUserPublicId) {
        if (caller == null) {
            return false;
        }
        return isAcademicReviewer(caller) || authorUserPublicId == null
                || authorUserPublicId.equals(caller.userId());
    }

    /** The platform admin or an academic manager: the roles that approve academic work. */
    public static boolean isAcademicReviewer(CurrentUser caller) {
        return caller != null && (caller.hasRole(SecurityRoles.PLATFORM_ADMIN)
                || caller.hasRole(SecurityRoles.ACADEMIC_MANAGER));
    }

    /** Platform roles are tenantless and tenant roles are tenant-bound. */
    public static boolean hasValidScope(CurrentUser caller) {
        if (caller == null || caller.roles().isEmpty()) {
            return false;
        }
        boolean hasPlatformRole = caller.roles().stream().anyMatch(SecurityRoles::isPlatformRole);
        boolean hasTenantRole = caller.roles().stream().anyMatch(SecurityRoles::isTenantRole);
        if (hasPlatformRole == hasTenantRole) {
            return false;
        }
        return hasPlatformRole == (caller.tenantId() == null);
    }
}
