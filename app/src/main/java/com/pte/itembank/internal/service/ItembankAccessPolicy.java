package com.pte.itembank.internal.service;

import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityPolicy;
import com.pte.shared.security.SecurityCapability;
import com.pte.shared.security.SecurityRoles;
import org.springframework.stereotype.Component;

/** Platform question-bank write policy after the private bank is retired. */
@Component
public class ItembankAccessPolicy {

    public boolean canWrite(CurrentUser caller) {
        return SecurityPolicy.canCreateAcademicDraft(caller);
    }

    public boolean canApprove(CurrentUser caller) {
        return SecurityPolicy.hasCapability(caller, SecurityCapability.ACADEMIC_APPROVE);
    }

    public boolean canModifyDraft(CurrentUser caller, java.util.UUID authorUserPublicId) {
        return SecurityPolicy.canModifyAcademicDraft(caller, authorUserPublicId);
    }

    /** For questions a platform admin may sign off their own; everyone else needs a second person. */
    public boolean canReview(CurrentUser caller, java.util.UUID authorUserPublicId) {
        return isPlatformAdmin(caller) || SecurityPolicy.canReviewAcademic(caller, authorUserPublicId);
    }

    public boolean canPublish(CurrentUser caller, java.util.UUID authorUserPublicId) {
        return isPlatformAdmin(caller) || SecurityPolicy.canPublishAcademic(caller, authorUserPublicId);
    }

    private static boolean isPlatformAdmin(CurrentUser caller) {
        return SecurityPolicy.hasValidScope(caller) && caller.hasRole(SecurityRoles.PLATFORM_ADMIN);
    }

    public boolean canArchivePublished(CurrentUser caller, java.util.UUID authorUserPublicId) {
        return SecurityPolicy.canArchivePublishedAcademic(caller, authorUserPublicId);
    }
}
